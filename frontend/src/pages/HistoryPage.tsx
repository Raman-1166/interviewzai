import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { api } from '../api/endpoints';
import { DemoScoreBadge, EmptyState, ErrorState, Pagination, SkeletonTableRows } from '../components/UiStates';
import { useDebouncedValue } from '../hooks/useDebouncedValue';

export function HistoryPage() {
  const [search, setSearch] = useState('');
  const [type, setType] = useState<'' | 'INTERVIEW' | 'TRAINING'>('');
  const [minScore, setMinScore] = useState('');
  const [page, setPage] = useState(0);
  const debouncedSearch = useDebouncedValue(search, 300);

  const historyQuery = useQuery({
    queryKey: ['history', debouncedSearch, type, minScore, page],
    queryFn: () => api.history.search({ q: debouncedSearch, type, minScore, page, size: 15 }),
  });

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>History</h1>
          <p>Search across all past interviews and training attempts.</p>
        </div>
      </div>

      <div className="card grid-3">
        <div className="field">
          <label htmlFor="h-q">Search title / question</label>
          <input
            id="h-q"
            type="search"
            placeholder="Search history…"
            value={search}
            onChange={(e) => { setSearch(e.target.value); setPage(0); }}
          />
        </div>
        <div className="field">
          <label htmlFor="h-type">Type</label>
          <select id="h-type" value={type} onChange={(e) => { setType(e.target.value as '' | 'INTERVIEW' | 'TRAINING'); setPage(0); }}>
            <option value="">All</option>
            <option value="INTERVIEW">Interviews</option>
            <option value="TRAINING">Training attempts</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="h-min">Minimum score</label>
          <input id="h-min" type="number" min="1" max="10" step="0.5" placeholder="e.g. 7" value={minScore} onChange={(e) => { setMinScore(e.target.value); setPage(0); }} />
        </div>
      </div>

      {historyQuery.isError ? (
        <ErrorState message="Could not load history." onRetry={() => historyQuery.refetch()} />
      ) : !historyQuery.isLoading && historyQuery.data!.items.length === 0 ? (
        <EmptyState
          title="No history items found"
          description="Complete a mock interview or practice attempt to build your timeline."
          action={<Link className="btn btn-primary" to="/training">Start Training</Link>}
        />
      ) : (
        <div className="card">
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>Title</th>
                  <th>Type</th>
                  <th>Status</th>
                  <th>Score</th>
                  <th>Date</th>
                </tr>
              </thead>
              {historyQuery.isLoading ? (
                <SkeletonTableRows rows={5} cols={5} />
              ) : (
                <tbody>
                  {historyQuery.data!.items.map((item) => (
                    <tr key={`${item.type}-${item.id}`}>
                      <td>
                        {item.type === 'INTERVIEW' ? (
                          <Link to={`/interviews/${item.id}`} style={{ fontWeight: 600 }}>{item.title}</Link>
                        ) : (
                          <span style={{ fontWeight: 600 }}>{item.title}</span>
                        )}
                        <div className="field-hint">{item.subtitle}</div>
                      </td>
                      <td><span className="badge badge-neutral">{item.type}</span></td>
                      <td><span className="badge badge-primary">{item.status}</span></td>
                      <td className="tabular">
                        {item.overallScore != null ? `${item.overallScore.toFixed(2)}/10` : '—'}
                        {item.isDemoScore && <span style={{ marginLeft: 6 }}><DemoScoreBadge label="Demo" /></span>}
                      </td>
                      <td className="field-hint">{new Date(item.createdAt).toLocaleDateString()}</td>
                    </tr>
                  ))}
                </tbody>
              )}
            </table>
          </div>
          {historyQuery.data && (
            <Pagination
              page={historyQuery.data.page}
              totalPages={historyQuery.data.totalPages}
              totalItems={historyQuery.data.totalItems}
              onPageChange={setPage}
            />
          )}
        </div>
      )}
    </div>
  );
}
