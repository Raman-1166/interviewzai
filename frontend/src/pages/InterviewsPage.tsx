import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { api } from '../api/endpoints';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../components/ToastProvider';
import { EmptyState, ErrorState, Pagination, SkeletonCard } from '../components/UiStates';

export function InterviewsPage() {
  const { user } = useAuth();
  const { pushToast } = useToast();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [title, setTitle] = useState('');
  const [targetRole, setTargetRole] = useState('');
  const [questionCount, setQuestionCount] = useState(10);
  const [voiceEnabled, setVoiceEnabled] = useState(true);
  const [page, setPage] = useState(0);

  const listQuery = useQuery({
    queryKey: ['interviews', 'list', page],
    queryFn: () => api.interviews.list({ page, size: 10 }),
  });

  const createMutation = useMutation({
    mutationFn: api.interviews.create,
    onSuccess: (created) => {
      queryClient.invalidateQueries({ queryKey: ['interviews'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      navigate(`/interviews/${created.session.id}`);
    },
    onError: (err) => pushToast(err instanceof ApiError ? err.message : 'Could not start interview.', 'error'),
  });

  const deleteMutation = useMutation({
    mutationFn: api.interviews.remove,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['interviews'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      queryClient.invalidateQueries({ queryKey: ['history'] });
      pushToast('Interview and linked evaluations deleted.', 'info');
    },
  });

  const onStart = (e: FormEvent) => {
    e.preventDefault();
    createMutation.mutate({
      title: title.trim() || undefined,
      targetRole: targetRole.trim() || undefined,
      questionCount,
      voiceEnabled,
    });
  };

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>AI HR Interviews</h1>
          <p>Run 10–12 resume-grounded HR questions (including follow-ups) by voice or text.</p>
        </div>
      </div>

      {user && !user.emailVerified ? (
        <div className="banner banner-warning">
          <span>Please verify your email address before starting a live AI interview.</span>
        </div>
      ) : (
        <form className="card stack" onSubmit={onStart}>
          <h2 style={{ margin: 0 }}>Start New Mock Interview</h2>
          <div className="grid-3">
            <div className="field">
              <label htmlFor="int-title">Session title (optional)</label>
              <input id="int-title" placeholder="e.g. Spring Backend HR Round" value={title} onChange={(e) => setTitle(e.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="int-role">Target role (optional)</label>
              <input id="int-role" placeholder="e.g. Senior Java Engineer" value={targetRole} onChange={(e) => setTargetRole(e.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="int-count">Total questions (incl. follow-ups)</label>
              <select id="int-count" value={questionCount} onChange={(e) => setQuestionCount(Number(e.target.value))}>
                <option value={10}>10 questions</option>
                <option value={11}>11 questions</option>
                <option value={12}>12 questions</option>
              </select>
            </div>
          </div>
          <div className="row-between">
            <label className="checkbox-row">
              <input type="checkbox" checked={voiceEnabled} onChange={(e) => setVoiceEnabled(e.target.checked)} />
              <span>Enable live voice answers (consent + browser speech disclosure shown before mic access)</span>
            </label>
            <button type="submit" className="btn btn-primary" disabled={createMutation.isPending}>
              {createMutation.isPending ? 'Preparing…' : 'Create Interview'}
            </button>
          </div>
        </form>
      )}

      {listQuery.isLoading ? (
        <SkeletonCard lines={4} />
      ) : listQuery.isError ? (
        <ErrorState message="Could not load interviews." onRetry={() => listQuery.refetch()} />
      ) : listQuery.data!.items.length === 0 ? (
        <EmptyState
          title="No interviews yet"
          description="Create your first 10–12 question interview above to receive structured feedback and a session report."
        />
      ) : (
        <>
          <div className="stack">
            {listQuery.data!.items.map((s) => (
              <div key={s.id} className="card interactive row-between">
                <div className="stack" style={{ gap: 6 }}>
                  <div className="row">
                    <strong style={{ fontSize: 16 }}>{s.title}</strong>
                    <span className={`badge ${s.status === 'COMPLETED' ? 'badge-success' : s.status === 'IN_PROGRESS' ? 'badge-primary' : 'badge-neutral'}`}>
                      {s.status}
                    </span>
                    {s.voiceEnabled && <span className="badge badge-neutral">Voice</span>}
                  </div>
                  <p className="field-hint tabular">
                    {s.answeredCount}/{s.targetQuestionCount} answered
                    {s.targetRole ? ` · ${s.targetRole}` : ''}
                    {s.overallScore != null ? ` · Overall ${s.overallScore.toFixed(2)}/10` : ''}
                  </p>
                </div>
                <div className="row">
                  <Link className="btn btn-primary btn-sm" to={`/interviews/${s.id}`}>
                    {s.status === 'COMPLETED' ? 'View Report' : 'Open Room'}
                  </Link>
                  <button
                    type="button"
                    className="btn btn-ghost btn-sm"
                    onClick={() => {
                      if (window.confirm('Delete this interview and all linked evaluations permanently?')) {
                        deleteMutation.mutate(s.id);
                      }
                    }}
                  >
                    Delete
                  </button>
                </div>
              </div>
            ))}
          </div>
          <Pagination
            page={listQuery.data!.page}
            totalPages={listQuery.data!.totalPages}
            totalItems={listQuery.data!.totalItems}
            onPageChange={setPage}
          />
        </>
      )}
    </div>
  );
}
