import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../api/client';
import { api } from '../api/endpoints';
import type { AdminQuestionDto, QuestionDifficulty } from '../api/types';
import { useToast } from '../components/ToastProvider';
import { ErrorState, Modal, Pagination, SkeletonTableRows } from '../components/UiStates';
import { useDebouncedValue } from '../hooks/useDebouncedValue';

export function AdminPage() {
  const queryClient = useQueryClient();
  const { pushToast } = useToast();

  const [tab, setTab] = useState<'questions' | 'audit'>('questions');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const debounced = useDebouncedValue(search, 300);

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<AdminQuestionDto | null>(null);
  const [category, setCategory] = useState('');
  const [difficulty, setDifficulty] = useState<QuestionDifficulty>('MEDIUM');
  const [questionText, setQuestionText] = useState('');
  const [hint, setHint] = useState('');
  const [tags, setTags] = useState('');

  const metricsQuery = useQuery({ queryKey: ['admin', 'metrics'], queryFn: api.admin.metrics });
  const questionsQuery = useQuery({
    queryKey: ['admin', 'questions', debounced, page],
    queryFn: () => api.admin.listQuestions({ q: debounced, page, size: 15 }),
    enabled: tab === 'questions',
  });
  const auditQuery = useQuery({
    queryKey: ['admin', 'audit', page],
    queryFn: () => api.admin.auditLogs({ page, size: 20 }),
    enabled: tab === 'audit',
  });

  const saveMutation = useMutation({
    mutationFn: () => {
      const payload = {
        category: category.trim(),
        difficulty,
        questionText: questionText.trim(),
        evaluationHint: hint.trim() || undefined,
        tags: tags.split(',').map((t) => t.trim()).filter(Boolean),
      };
      return editing ? api.admin.updateQuestion(editing.id, payload) : api.admin.createQuestion(payload);
    },
    onSuccess: () => {
      setModalOpen(false);
      queryClient.invalidateQueries({ queryKey: ['admin'] });
      queryClient.invalidateQueries({ queryKey: ['questions'] });
      pushToast(editing ? 'Question updated.' : 'Question created.', 'success');
    },
    onError: (err) => pushToast(err instanceof ApiError ? err.message : 'Save failed.', 'error'),
  });

  const openCreate = () => {
    setEditing(null);
    setCategory('');
    setDifficulty('MEDIUM');
    setQuestionText('');
    setHint('');
    setTags('');
    setModalOpen(true);
  };

  const openEdit = (q: AdminQuestionDto) => {
    setEditing(q);
    setCategory(q.category);
    setDifficulty(q.difficulty);
    setQuestionText(q.questionText);
    setHint(q.evaluationHint ?? '');
    setTags(q.tags.join(', '));
    setModalOpen(true);
  };

  const onSave = (e: FormEvent) => {
    e.preventDefault();
    saveMutation.mutate();
  };

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>Admin Panel</h1>
          <p>Manage the HR question bank, review aggregate metrics, and inspect audit logs (no user PII).</p>
        </div>
        <button type="button" className="btn btn-primary" onClick={openCreate}>New Question</button>
      </div>

      {metricsQuery.data && (
        <div className="grid-4">
          <div className="card kpi-card"><span className="kpi-label">Active Questions</span><span className="kpi-value tabular">{metricsQuery.data.activeQuestions}</span></div>
          <div className="card kpi-card"><span className="kpi-label">Total Users</span><span className="kpi-value tabular">{metricsQuery.data.totalUsers}</span></div>
          <div className="card kpi-card"><span className="kpi-label">Completed Interviews</span><span className="kpi-value tabular">{metricsQuery.data.completedSessions}</span></div>
          <div className="card kpi-card"><span className="kpi-label">Training Attempts</span><span className="kpi-value tabular">{metricsQuery.data.totalPracticeAttempts}</span></div>
        </div>
      )}

      <div className="tabs" role="tablist">
        <button type="button" role="tab" aria-selected={tab === 'questions'} className={`tab ${tab === 'questions' ? 'active' : ''}`} onClick={() => { setTab('questions'); setPage(0); }}>
          Questions
        </button>
        <button type="button" role="tab" aria-selected={tab === 'audit'} className={`tab ${tab === 'audit' ? 'active' : ''}`} onClick={() => { setTab('audit'); setPage(0); }}>
          Audit Logs
        </button>
      </div>

      {tab === 'questions' ? (
        <div className="card stack">
          <input
            type="search"
            aria-label="Search admin questions"
            placeholder="Search questions…"
            value={search}
            onChange={(e) => { setSearch(e.target.value); setPage(0); }}
            style={{ maxWidth: 340, padding: '8px 12px', borderRadius: 8, border: '1px solid var(--border-strong)' }}
          />
          {questionsQuery.isError ? (
            <ErrorState message="Could not load admin questions." onRetry={() => questionsQuery.refetch()} />
          ) : (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr><th>Question</th><th>Category</th><th>Difficulty</th><th>Status</th><th>Actions</th></tr>
                </thead>
                {questionsQuery.isLoading ? (
                  <SkeletonTableRows rows={5} cols={5} />
                ) : (
                  <tbody>
                    {questionsQuery.data!.items.map((q) => (
                      <tr key={q.id}>
                        <td>{q.questionText}</td>
                        <td>{q.category}</td>
                        <td><span className="badge badge-neutral">{q.difficulty}</span></td>
                        <td>
                          <span className={`badge ${q.active ? 'badge-success' : 'badge-warning'}`}>
                            {q.active ? 'Active' : 'Archived'}
                          </span>
                        </td>
                        <td>
                          <div className="row">
                            <button type="button" className="btn btn-secondary btn-sm" onClick={() => openEdit(q)}>Edit</button>
                            <button
                              type="button"
                              className="btn btn-ghost btn-sm"
                              onClick={() => api.admin.setStatus(q.id, !q.active).then(() => {
                                queryClient.invalidateQueries({ queryKey: ['admin'] });
                                queryClient.invalidateQueries({ queryKey: ['questions'] });
                              })}
                            >
                              {q.active ? 'Archive' : 'Restore'}
                            </button>
                            <button
                              type="button"
                              className="btn btn-ghost btn-sm"
                              onClick={() => {
                                if (window.confirm('Delete this question permanently?')) {
                                  api.admin.deleteQuestion(q.id).then(() => {
                                    queryClient.invalidateQueries({ queryKey: ['admin'] });
                                    queryClient.invalidateQueries({ queryKey: ['questions'] });
                                  });
                                }
                              }}
                            >
                              Delete
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                )}
              </table>
            </div>
          )}
          {questionsQuery.data && (
            <Pagination page={questionsQuery.data.page} totalPages={questionsQuery.data.totalPages} totalItems={questionsQuery.data.totalItems} onPageChange={setPage} />
          )}
        </div>
      ) : (
        <div className="card">
          <div className="table-wrap">
            <table className="table">
              <thead><tr><th>Time</th><th>Action</th><th>Entity</th><th>Metadata</th></tr></thead>
              {auditQuery.isLoading ? (
                <SkeletonTableRows rows={5} cols={4} />
              ) : (
                <tbody>
                  {(auditQuery.data?.items ?? []).map((log) => (
                    <tr key={log.id}>
                      <td className="field-hint">{new Date(log.createdAt).toLocaleString()}</td>
                      <td><span className="badge badge-primary">{log.action}</span></td>
                      <td className="tabular">{log.entityType}</td>
                      <td className="field-hint">{JSON.stringify(log.metadata)}</td>
                    </tr>
                  ))}
                </tbody>
              )}
            </table>
          </div>
          {auditQuery.data && (
            <Pagination page={auditQuery.data.page} totalPages={auditQuery.data.totalPages} totalItems={auditQuery.data.totalItems} onPageChange={setPage} />
          )}
        </div>
      )}

      <Modal open={modalOpen} title={editing ? 'Edit Question' : 'Create Question'} onClose={() => setModalOpen(false)}>
        <form className="stack" onSubmit={onSave}>
          <div className="grid-2">
            <div className="field">
              <label htmlFor="aq-cat">Category</label>
              <input id="aq-cat" required maxLength={80} value={category} onChange={(e) => setCategory(e.target.value)} />
            </div>
            <div className="field">
              <label htmlFor="aq-diff">Difficulty</label>
              <select id="aq-diff" value={difficulty} onChange={(e) => setDifficulty(e.target.value as QuestionDifficulty)}>
                <option value="EASY">Easy</option>
                <option value="MEDIUM">Medium</option>
                <option value="HARD">Hard</option>
              </select>
            </div>
          </div>
          <div className="field">
            <label htmlFor="aq-text">Question text</label>
            <textarea id="aq-text" required minLength={8} maxLength={600} value={questionText} onChange={(e) => setQuestionText(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="aq-hint">Evaluation hint (optional)</label>
            <input id="aq-hint" maxLength={500} value={hint} onChange={(e) => setHint(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="aq-tags">Tags (comma-separated)</label>
            <input id="aq-tags" value={tags} onChange={(e) => setTags(e.target.value)} />
          </div>
          <div className="row" style={{ justifyContent: 'flex-end' }}>
            <button type="button" className="btn btn-secondary" onClick={() => setModalOpen(false)}>Cancel</button>
            <button type="submit" className="btn btn-primary" disabled={saveMutation.isPending}>
              {saveMutation.isPending ? 'Saving…' : 'Save'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
