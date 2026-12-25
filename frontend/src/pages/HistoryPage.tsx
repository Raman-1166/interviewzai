import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { deleteAttempt, getAttempt, listAttempts } from '../api/attempts';
import type { Attempt, AttemptSummary, PageResponse } from '../api/types';
import { ErrorBanner } from '../components/ErrorBanner';
import { FeedbackCard } from '../components/FeedbackCard';
import { errorMessage, formatDate } from '../utils/format';

const PAGE_SIZE = 10;

export function HistoryPage() {
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<AttemptSummary> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [detail, setDetail] = useState<Attempt | null>(null);
  const [detailLoadingId, setDetailLoadingId] = useState<number | null>(null);
  const [confirmId, setConfirmId] = useState<number | null>(null);
  const [deletingId, setDeletingId] = useState<number | null>(null);

  const load = useCallback(async (targetPage: number) => {
    setLoading(true);
    setError(null);
    try {
      setData(await listAttempts(targetPage, PAGE_SIZE));
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load(page);
  }, [page, load]);

  async function toggleDetail(id: number) {
    if (detail?.id === id) {
      setDetail(null);
      return;
    }
    setDetailLoadingId(id);
    setError(null);
    try {
      setDetail(await getAttempt(id));
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setDetailLoadingId(null);
    }
  }

  async function handleDelete(id: number) {
    setDeletingId(id);
    setError(null);
    try {
      await deleteAttempt(id);
      setConfirmId(null);
      if (detail?.id === id) {
        setDetail(null);
      }
      if (data && data.content.length === 1 && page > 0) {
        setPage(page - 1);
      } else {
        await load(page);
      }
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setDeletingId(null);
    }
  }

  return (
    <section>
      <div className="page-head">
        <h1>Your history</h1>
        <p className="muted">Open any attempt to read the feedback again, or delete attempts you do not want to keep.</p>
      </div>

      {error && <ErrorBanner message={error} onRetry={() => void load(page)} />}

      {loading && !data ? (
        <p className="page-loading">Loading your attempts...</p>
      ) : data && data.totalElements === 0 ? (
        <div className="card empty-state">
          <h2>No saved attempts yet</h2>
          <p className="muted">Answer a question and the feedback is saved here.</p>
          <Link className="btn btn-primary" to="/">
            Pick a question
          </Link>
        </div>
      ) : data ? (
        <>
          <ul className="history-list">
            {data.content.map((item) => (
              <li key={item.id} className="card history-item">
                <div className="history-top">
                  <div>
                    <span className="badge">{item.category}</span>
                    <p className="history-question">{item.questionText}</p>
                  </div>
                  <div className="pill-row" aria-label="Scores">
                    <span className="pill">
                      Clarity <strong>{item.clarityScore}</strong>
                    </span>
                    <span className="pill">
                      Structure <strong>{item.structureScore}</strong>
                    </span>
                    <span className="pill">
                      Length <strong>{item.lengthScore}</strong>
                    </span>
                    <span className="pill pill-strong">
                      Average <strong>{item.averageScore.toFixed(1)}</strong>
                    </span>
                  </div>
                </div>

                <div className="history-bottom">
                  <span className="muted small">{formatDate(item.createdAt)}</span>
                  <div className="history-actions">
                    <button
                      type="button"
                      className="btn btn-ghost btn-small"
                      onClick={() => void toggleDetail(item.id)}
                      disabled={detailLoadingId === item.id}
                    >
                      {detailLoadingId === item.id
                        ? 'Loading...'
                        : detail?.id === item.id
                          ? 'Hide feedback'
                          : 'View feedback'}
                    </button>
                    {confirmId === item.id ? (
                      <span className="confirm-row">
                        <span>Delete this attempt?</span>
                        <button
                          type="button"
                          className="btn btn-danger btn-small"
                          onClick={() => void handleDelete(item.id)}
                          disabled={deletingId === item.id}
                        >
                          {deletingId === item.id ? 'Deleting...' : 'Yes, delete'}
                        </button>
                        <button
                          type="button"
                          className="btn btn-ghost btn-small"
                          onClick={() => setConfirmId(null)}
                          disabled={deletingId === item.id}
                        >
                          Cancel
                        </button>
                      </span>
                    ) : (
                      <button
                        type="button"
                        className="btn btn-danger btn-small"
                        onClick={() => setConfirmId(item.id)}
                      >
                        Delete
                      </button>
                    )}
                  </div>
                </div>

                {detail?.id === item.id && <FeedbackCard attempt={detail} />}
              </li>
            ))}
          </ul>

          {data.totalPages > 1 && (
            <nav className="pagination" aria-label="History pages">
              <button
                type="button"
                className="btn btn-ghost btn-small"
                onClick={() => setPage(page - 1)}
                disabled={page === 0 || loading}
              >
                Previous
              </button>
              <span className="muted small">
                Page {data.page + 1} of {data.totalPages}
              </span>
              <button
                type="button"
                className="btn btn-ghost btn-small"
                onClick={() => setPage(page + 1)}
                disabled={data.last || loading}
              >
                Next
              </button>
            </nav>
          )}
        </>
      ) : null}
    </section>
  );
}
