import { useRef, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useSearchParams } from 'react-router-dom';
import { ApiError, createIdempotencyKey } from '../api/client';
import { api } from '../api/endpoints';
import type { AttemptComparisonResponse, SourceTurnComparisonResponse, TrainingAttemptDto } from '../api/types';
import { BookmarkButton } from '../components/BookmarkButton';
import { EvaluationCard } from '../components/EvaluationCard';
import { useToast } from '../components/ToastProvider';
import { DemoScoreBadge, ErrorState, SkeletonCard } from '../components/UiStates';

export function TrainingPage() {
  const [params] = useSearchParams();
  const initialQuestionId = params.get('questionId') ?? '';
  const sourceTurnId = params.get('sourceTurnId') ?? '';
  const queryClient = useQueryClient();
  const { pushToast } = useToast();

  const [questionId, setQuestionId] = useState(initialQuestionId);
  const [retryOfId, setRetryOfId] = useState<string>('');
  const [attachResume, setAttachResume] = useState(false);
  const [answer, setAnswer] = useState('');
  const [latest, setLatest] = useState<TrainingAttemptDto | null>(null);
  const [comparison, setComparison] = useState<AttemptComparisonResponse | null>(null);
  const [turnComparison, setTurnComparison] = useState<SourceTurnComparisonResponse | null>(null);
  const pendingKeyRef = useRef<string | null>(null);

  const questionsQuery = useQuery({
    queryKey: ['questions', 'picker'],
    queryFn: () => api.questions.list({ page: 0, size: 50 }),
    staleTime: 5 * 60_000,
  });

  const activeQuestionId = questionId || (sourceTurnId ? '' : questionsQuery.data?.items[0]?.id ?? '');

  const historyQuery = useQuery({
    queryKey: ['training', 'history', activeQuestionId],
    queryFn: () => api.training.questionHistory(activeQuestionId),
    enabled: Boolean(activeQuestionId),
  });

  const submitMutation = useMutation({
    mutationFn: () => {
      if (!pendingKeyRef.current) pendingKeyRef.current = createIdempotencyKey();
      return api.training.submit(
        {
          questionId: !sourceTurnId && !retryOfId ? activeQuestionId : undefined,
          sourceTurnId: sourceTurnId && !retryOfId ? sourceTurnId : undefined,
          retryOfAttemptId: retryOfId || undefined,
          attachActiveResume: attachResume,
          answerText: answer.trim(),
          inputMode: 'TEXT',
        },
        pendingKeyRef.current,
      );
    },
    onSuccess: async (attempt) => {
      pendingKeyRef.current = null;
      setLatest(attempt);
      setAnswer('');
      queryClient.invalidateQueries({ queryKey: ['training'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      queryClient.invalidateQueries({ queryKey: ['history'] });

      if (attempt.retryOfAttemptId) {
        const cmp = await api.training.compare(attempt.retryOfAttemptId, attempt.id);
        setComparison(cmp);
        setTurnComparison(null);
      } else if (attempt.sourceTurnId) {
        const cmp = await api.training.compareSourceTurn(attempt.id);
        setTurnComparison(cmp);
        setComparison(null);
      }
      setRetryOfId(attempt.id);
      pushToast('Attempt evaluated!', 'success');
    },
    onError: (err) => pushToast(err instanceof ApiError ? err.message : 'Evaluation failed.', 'error'),
  });

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    if (!answer.trim()) return;
    submitMutation.mutate();
  };

  const wordCount = answer.trim() ? answer.trim().split(/\s+/).length : 0;
  const activeDelta = comparison?.delta ?? turnComparison?.delta;

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>Training Mode</h1>
          <p>Practice one question, review tips, retry, and compare score improvements side by side.</p>
        </div>
      </div>

      {questionsQuery.isLoading ? (
        <SkeletonCard lines={4} />
      ) : questionsQuery.isError ? (
        <ErrorState message="Could not load question bank." onRetry={() => questionsQuery.refetch()} />
      ) : (
        <form className="card stack" onSubmit={onSubmit}>
          {!sourceTurnId && (
            <div className="field">
              <label htmlFor="tr-q">Choose question</label>
              <select
                id="tr-q"
                value={activeQuestionId}
                onChange={(e) => {
                  setQuestionId(e.target.value);
                  setRetryOfId('');
                  setLatest(null);
                  setComparison(null);
                  setTurnComparison(null);
                }}
              >
                {(questionsQuery.data?.items ?? []).map((q) => (
                  <option key={q.id} value={q.id}>[{q.category}] {q.questionText}</option>
                ))}
              </select>
            </div>
          )}

          {sourceTurnId && (
            <div className="banner banner-info">
              <span>Retrying a question from your previous interview — your new score will be compared directly against it.</span>
            </div>
          )}

          <div className="field">
            <div className="row-between">
              <label htmlFor="tr-ans">Your answer</label>
              <span className="field-hint tabular">{wordCount} words (aim 90–220)</span>
            </div>
            <textarea
              id="tr-ans"
              rows={6}
              required
              placeholder="Write your structured STAR answer…"
              value={answer}
              onChange={(e) => {
                setAnswer(e.target.value);
                pendingKeyRef.current = null;
              }}
            />
          </div>

          <div className="row-between">
            <label className="checkbox-row">
              <input type="checkbox" checked={attachResume} onChange={(e) => setAttachResume(e.target.checked)} />
              <span>Score against my active resume (when off, Resume Consistency shows N/A)</span>
            </label>
            <button type="submit" className="btn btn-primary" disabled={submitMutation.isPending || !answer.trim()}>
              {submitMutation.isPending ? 'Evaluating…' : retryOfId ? 'Submit Retry & Compare' : 'Submit & Score'}
            </button>
          </div>
        </form>
      )}

      {activeDelta && (
        <div className="card stack">
          <div className="row-between">
            <div className="row">
              <h2 style={{ margin: 0 }}>Score Comparison (Retry vs Previous)</h2>
              {(comparison?.current.evaluation?.isDemoScore || turnComparison?.attempt.evaluation?.isDemoScore) && (
                <DemoScoreBadge />
              )}
            </div>
            <span className={`badge ${activeDelta.improved ? 'badge-success' : 'badge-warning'} tabular`}>
              Overall {activeDelta.overallDelta >= 0 ? `+${activeDelta.overallDelta.toFixed(2)}` : activeDelta.overallDelta.toFixed(2)}
            </span>
          </div>
          <div className="grid-4">
            <DeltaTile label="Relevance" delta={activeDelta.relevanceDelta} />
            <DeltaTile label="Clarity" delta={activeDelta.clarityDelta} />
            <DeltaTile label="Structure" delta={activeDelta.structureDelta} />
            <DeltaTile label="Length" delta={activeDelta.lengthDelta} />
          </div>
          {activeDelta.resumeConsistencyDelta != null && (
            <p className="field-hint tabular">
              Resume Consistency delta: <strong>{activeDelta.resumeConsistencyDelta >= 0 ? `+${activeDelta.resumeConsistencyDelta}` : activeDelta.resumeConsistencyDelta}</strong>
            </p>
          )}
        </div>
      )}

      {latest?.evaluation && (
        <div className="stack" style={{ gap: 10 }}>
          <div className="row-between">
            <h2 style={{ margin: 0 }}>Attempt #{latest.attemptNumber} Feedback</h2>
            <BookmarkButton type="ATTEMPT" targetId={latest.id} label="training attempt" />
          </div>
          <EvaluationCard evaluation={latest.evaluation} />
        </div>
      )}

      {(historyQuery.data ?? []).length > 0 && (
        <div className="card stack">
          <h2 style={{ margin: 0 }}>Previous Attempts for This Question</h2>
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>Attempt</th>
                  <th>Overall</th>
                  <th>Words</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {historyQuery.data!.map((a) => (
                  <tr key={a.id}>
                    <td className="tabular">#{a.attemptNumber}</td>
                    <td className="tabular">
                      {a.evaluation?.overallScore.toFixed(2) ?? '—'}
                      {a.evaluation?.isDemoScore && <span style={{ marginLeft: 8 }}><DemoScoreBadge label="Demo" /></span>}
                    </td>
                    <td className="tabular">{a.wordCount}</td>
                    <td>
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() => {
                          setRetryOfId(a.id);
                          setLatest(a);
                        }}
                      >
                        Retry from #{a.attemptNumber}
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}

function DeltaTile({ label, delta }: { label: string; delta: number }) {
  const color = delta > 0 ? 'var(--success)' : delta < 0 ? 'var(--danger)' : 'var(--text-muted)';
  return (
    <div style={{ padding: 12, borderRadius: 8, background: 'var(--surface-subtle)' }}>
      <div className="kpi-label">{label}</div>
      <div className="tabular" style={{ fontSize: 22, fontWeight: 700, color }}>
        {delta > 0 ? `+${delta}` : delta}
      </div>
    </div>
  );
}
