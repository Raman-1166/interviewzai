import { useRef, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ApiError, createIdempotencyKey } from '../api/client';
import { api } from '../api/endpoints';
import { BookmarkButton } from '../components/BookmarkButton';
import { EvaluationCard } from '../components/EvaluationCard';
import { InterviewConsentModal } from '../components/InterviewConsentModal';
import { useToast } from '../components/ToastProvider';
import { DemoScoreBadge, ErrorState, SkeletonCard } from '../components/UiStates';
import { useVoiceAndCamera } from '../hooks/useVoiceAndCamera';

export function InterviewRoomPage() {
  const { id = '' } = useParams();
  const queryClient = useQueryClient();
  const { pushToast } = useToast();

  const [answer, setAnswer] = useState('');
  const [usedVoice, setUsedVoice] = useState(false);
  const [startedAtMs, setStartedAtMs] = useState<number>(() => Date.now());
  const pendingKeyRef = useRef<string | null>(null);
  const [lastTurnEval, setLastTurnEval] = useState<{ turnId: string; evaluation: import('../api/types').EvaluationDto } | null>(null);

  const sessionQuery = useQuery({
    queryKey: ['interviews', 'detail', id],
    queryFn: () => api.interviews.get(id),
    enabled: Boolean(id),
  });

  const reportQuery = useQuery({
    queryKey: ['interviews', 'report', id],
    queryFn: () => api.interviews.report(id),
    enabled: sessionQuery.data?.session.status === 'COMPLETED',
    refetchInterval: (q) =>
      q.state.data?.reportStatus === 'PENDING' || q.state.data?.reportStatus === 'PROCESSING' ? 2000 : false,
  });

  const voice = useVoiceAndCamera((chunk) => {
    setUsedVoice(true);
    setAnswer((prev) => (prev ? `${prev} ${chunk}` : chunk));
  });

  const consentMutation = useMutation({
    mutationFn: (body: {
      consentVersion: string;
      aiEvaluationAccepted: boolean;
      voiceRecordingAccepted: boolean;
      browserSpeechDisclosureAccepted: boolean;
    }) => api.interviews.consent(id, body),
    onSuccess: (updated) => {
      queryClient.setQueryData(['interviews', 'detail', id], updated);
      setStartedAtMs(Date.now());
      pushToast('Consent saved. Interview started!', 'success');
    },
    onError: (err) => pushToast(err instanceof ApiError ? err.message : 'Consent failed.', 'error'),
  });

  const submitMutation = useMutation({
    mutationFn: async () => {
      if (!pendingKeyRef.current) {
        pendingKeyRef.current = createIdempotencyKey();
      }
      const durationSeconds = Math.max(1, Math.round((Date.now() - startedAtMs) / 1000));
      return api.interviews.submitAnswer(
        id,
        {
          answerText: answer.trim(),
          inputMode: usedVoice ? 'VOICE' : 'TEXT',
          transcriptSource: usedVoice ? 'WEB_SPEECH' : 'TYPED',
          durationSeconds,
        },
        pendingKeyRef.current,
      );
    },
    onSuccess: (res) => {
      voice.stopListening();
      pendingKeyRef.current = null;
      setAnswer('');
      setUsedVoice(false);
      setStartedAtMs(Date.now());
      if (res.evaluatedTurn.evaluation) {
        setLastTurnEval({ turnId: res.evaluatedTurn.id, evaluation: res.evaluatedTurn.evaluation });
      }
      if (res.followUpInserted) {
        pushToast('Follow-up question added within your 10–12 question limit.', 'info');
      }
      queryClient.invalidateQueries({ queryKey: ['interviews', 'detail', id] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    },
    onError: (err) => {
      pushToast(err instanceof ApiError ? err.message : 'Answer submission failed. Retry safely (idempotent).', 'error');
    },
  });

  const skipMutation = useMutation({
    mutationFn: () => api.interviews.skip(id),
    onSuccess: () => {
      voice.stopListening();
      pendingKeyRef.current = null;
      setAnswer('');
      setUsedVoice(false);
      setStartedAtMs(Date.now());
      queryClient.invalidateQueries({ queryKey: ['interviews', 'detail', id] });
    },
  });

  if (sessionQuery.isLoading) return <SkeletonCard lines={6} />;
  if (sessionQuery.isError || !sessionQuery.data) {
    return <ErrorState message="Could not load interview session." onRetry={() => sessionQuery.refetch()} />;
  }

  const { session, realtimeConfig, turns } = sessionQuery.data;
  const currentTurn = turns.find((t) => t.status === 'ASKED');
  const progressPct = Math.round((session.answeredCount / Math.max(1, session.targetQuestionCount)) * 100);
  const wordCount = answer.trim() ? answer.trim().split(/\s+/).length : 0;

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <Link to="/interviews" style={{ fontSize: 13 }}>← Back to Interviews</Link>
          <h1 style={{ marginTop: 4 }}>{session.title}</h1>
          <p className="tabular">
            {session.answeredCount} / {session.targetQuestionCount} questions answered (cap includes follow-ups)
            {session.overallScore != null ? ` · Overall ${session.overallScore.toFixed(2)}/10` : ''}
          </p>
        </div>
        <span className={`badge ${session.status === 'COMPLETED' ? 'badge-success' : 'badge-primary'}`}>
          {session.status}
        </span>
      </div>

      <div className="progress-track" aria-label="Interview progress">
        <div className="progress-fill" style={{ width: `${progressPct}%` }} />
      </div>

      <InterviewConsentModal
        open={session.status === 'CREATED'}
        voiceEnabled={session.voiceEnabled}
        realtimeConfig={realtimeConfig}
        submitting={consentMutation.isPending}
        onCancel={() => window.history.back()}
        onConfirm={(payload) => consentMutation.mutate(payload)}
      />

      {session.status === 'IN_PROGRESS' && currentTurn && (
        <div className="voice-layout">
          <div className="card stack">
            <div className="row-between">
              <div className="row">
                <span className="badge badge-primary tabular">
                  Question {currentTurn.sequenceNo} of {session.targetQuestionCount}
                </span>
                {currentTurn.followupDepth > 0 && <span className="badge badge-warning">Follow-up</span>}
                {currentTurn.resumeBased && currentTurn.resumeRefLabel && (
                  <span className="badge badge-neutral">Resume: {currentTurn.resumeRefLabel}</span>
                )}
              </div>
              {voice.ttsSupported && (
                <button type="button" className="btn btn-ghost btn-sm" onClick={() => voice.speak(currentTurn.questionText)}>
                  Read aloud
                </button>
              )}
            </div>

            <h2 style={{ margin: 0, fontSize: 21, lineHeight: 1.35 }}>{currentTurn.questionText}</h2>

            {session.voiceEnabled && (
              <div className="row">
                <button
                  type="button"
                  className={`btn ${voice.listening ? 'btn-danger' : 'btn-secondary'} btn-sm`}
                  onClick={voice.listening ? voice.stopListening : voice.startListening}
                >
                  {voice.listening ? 'Stop Microphone' : 'Start Voice Answer'}
                </button>
                <span className="field-hint" aria-live="polite">
                  {voice.listening
                    ? voice.interimTranscript
                      ? `Hearing: "${voice.interimTranscript}"`
                      : 'Listening… speak clearly (or edit text below).'
                    : voice.speechSupported
                      ? 'Browser Web Speech ready'
                      : 'Voice STT unsupported — type below'}
                </span>
              </div>
            )}

            {voice.voiceError && <div className="banner banner-warning" role="alert">{voice.voiceError}</div>}

            <div className="field">
              <div className="row-between">
                <label htmlFor="ans-box">Your answer</label>
                <span className="field-hint tabular">{wordCount} words (target ~90–220)</span>
              </div>
              <textarea
                id="ans-box"
                rows={6}
                placeholder="Structure with Situation, Task, Action, and Result…"
                value={answer}
                onChange={(e) => {
                  setAnswer(e.target.value);
                  pendingKeyRef.current = null;
                }}
              />
            </div>

            <div className="row-between">
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                disabled={skipMutation.isPending || submitMutation.isPending}
                onClick={() => skipMutation.mutate()}
              >
                Skip question
              </button>
              <button
                type="button"
                className="btn btn-primary"
                disabled={!answer.trim() || submitMutation.isPending}
                onClick={() => submitMutation.mutate()}
              >
                {submitMutation.isPending ? 'Evaluating…' : 'Submit Answer'}
              </button>
            </div>
          </div>

          <aside className="stack">
            <div className="card stack">
              <div className="row-between">
                <h3 style={{ margin: 0 }}>Optional Camera Preview</h3>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={voice.cameraOn ? voice.stopCamera : voice.startCamera}
                >
                  {voice.cameraOn ? 'Turn off' : 'Enable preview'}
                </button>
              </div>
              {voice.cameraOn ? (
                <video ref={voice.videoRef} autoPlay playsInline muted className="camera-preview" />
              ) : (
                <div className="camera-preview" style={{ display: 'grid', placeItems: 'center', color: '#cbd5e1', fontSize: 13 }}>
                  Camera off
                </div>
              )}
              <p className="field-hint" style={{ margin: 0 }}>
                Local preview only — <strong>no video is ever recorded or stored</strong>.
              </p>
              {voice.cameraError && <p className="field-error">{voice.cameraError}</p>}
            </div>

            {lastTurnEval && (
              <div className="card stack">
                <div className="row-between">
                  <strong style={{ fontSize: 14 }}>Previous answer score</strong>
                  {lastTurnEval.evaluation.isDemoScore && <DemoScoreBadge label="Demo Score" />}
                </div>
                <div className="row-between">
                  <span className="kpi-value tabular">{lastTurnEval.evaluation.overallScore.toFixed(2)}/10</span>
                  <Link className="btn btn-secondary btn-sm" to={`/training?sourceTurnId=${lastTurnEval.turnId}`}>
                    Retry in Training
                  </Link>
                </div>
              </div>
            )}
          </aside>
        </div>
      )}

      {session.status === 'COMPLETED' && (
        <div className="card stack">
          <div className="row-between">
            <h2 style={{ margin: 0 }}>Session Report</h2>
            {reportQuery.data?.report?.isDemoReport && <DemoScoreBadge label="Demo Report (Mock AI)" />}
          </div>
          {reportQuery.data?.reportStatus === 'COMPLETED' && reportQuery.data.report ? (
            <div className="stack">
              <p style={{ margin: 0, fontSize: 15 }}>{reportQuery.data.report.executiveSummary}</p>
              <div className="grid-2">
                <div>
                  <h3 style={{ fontSize: 14 }}>Strengths</h3>
                  <ul>{reportQuery.data.report.strengths.map((s, i) => <li key={i}>{s}</li>)}</ul>
                </div>
                <div>
                  <h3 style={{ fontSize: 14 }}>Top Drills</h3>
                  <ul>{reportQuery.data.report.topDrills.map((d, i) => <li key={i}>{d}</li>)}</ul>
                </div>
              </div>
              <p className="field-hint">{reportQuery.data.report.consistencyAudit}</p>
            </div>
          ) : (
            <p className="field-hint" aria-live="polite">
              Report status: <strong>{reportQuery.data?.reportStatus ?? session.reportStatus}</strong> —
              generated asynchronously by the background worker (per-turn scores are already available below).
            </p>
          )}
        </div>
      )}

      <div className="stack">
        <h2>Turn-by-Turn Review</h2>
        {turns.filter((t) => t.status === 'EVALUATED' || t.status === 'SKIPPED').map((t) => (
          <div key={t.id} className="stack" style={{ gap: 10 }}>
            <div className="card stack">
              <div className="row-between">
                <div className="row">
                  <span className="badge badge-neutral">#{t.sequenceNo}</span>
                  {t.followupDepth > 0 && <span className="badge badge-warning">Follow-up</span>}
                  <span className="badge badge-primary">{t.status}</span>
                </div>
                <BookmarkButton type="TURN" targetId={t.id} label="interview answer" />
              </div>
              <h3 style={{ margin: 0 }}>{t.questionText}</h3>
              {t.answerText && <p style={{ margin: 0, fontSize: 14, color: 'var(--text-muted)' }}>{t.answerText}</p>}
            </div>
            {t.evaluation && <EvaluationCard evaluation={t.evaluation} retryTurnId={t.id} />}
          </div>
        ))}
      </div>
    </div>
  );
}
