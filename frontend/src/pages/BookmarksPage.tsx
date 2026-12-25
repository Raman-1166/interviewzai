import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { api } from '../api/endpoints';
import type { BookmarkType } from '../api/types';
import { BookmarkButton } from '../components/BookmarkButton';
import { DemoScoreBadge, EmptyState, ErrorState, Pagination, SkeletonCard } from '../components/UiStates';

export function BookmarksPage() {
  const [type, setType] = useState<BookmarkType | ''>('');
  const [page, setPage] = useState(0);

  const query = useQuery({
    queryKey: ['bookmarks', 'list', type, page],
    queryFn: () => api.bookmarks.list({ type, page, size: 12 }),
  });

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>Bookmarks</h1>
          <p>Quickly revisit saved questions, interview turns, and training attempts.</p>
        </div>
      </div>

      <div className="tabs" role="tablist">
        {(['', 'QUESTION', 'TURN', 'ATTEMPT'] as const).map((t) => (
          <button
            key={t || 'ALL'}
            type="button"
            role="tab"
            aria-selected={type === t}
            className={`tab ${type === t ? 'active' : ''}`}
            onClick={() => { setType(t); setPage(0); }}
          >
            {t === '' ? 'All' : t === 'QUESTION' ? 'Questions' : t === 'TURN' ? 'Interview Answers' : 'Training Attempts'}
          </button>
        ))}
      </div>

      {query.isLoading ? (
        <div className="grid-2"><SkeletonCard lines={3} /><SkeletonCard lines={3} /></div>
      ) : query.isError ? (
        <ErrorState message="Could not load bookmarks." onRetry={() => query.refetch()} />
      ) : query.data!.items.length === 0 ? (
        <EmptyState
          title="No bookmarks saved yet"
          description="Tap the bookmark button on any question, interview answer, or training attempt to save it here."
          action={<Link className="btn btn-primary" to="/questions">Browse Questions</Link>}
        />
      ) : (
        <>
          <div className="grid-2">
            {query.data!.items.map((b) => (
              <div key={b.id} className="card stack">
                <div className="row-between" style={{ alignItems: 'flex-start' }}>
                  <div className="row">
                    <span className="badge badge-primary">{b.type}</span>
                    <span className="field-hint">{b.subtitle}</span>
                    {b.overallScore != null && (
                      <span className="badge badge-neutral tabular">{b.overallScore.toFixed(2)}/10</span>
                    )}
                    {b.isDemoScore && <DemoScoreBadge label="Demo" />}
                  </div>
                  <BookmarkButton type={b.type} targetId={b.targetId} label="bookmark" />
                </div>
                <h3 style={{ margin: 0 }}>{b.title}</h3>
                {b.note && <p className="field-hint">{b.note}</p>}
              </div>
            ))}
          </div>
          <Pagination
            page={query.data!.page}
            totalPages={query.data!.totalPages}
            totalItems={query.data!.totalItems}
            onPageChange={setPage}
          />
        </>
      )}
    </div>
  );
}
