import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { api } from '../api/endpoints';
import type { QuestionDifficulty } from '../api/types';
import { BookmarkButton } from '../components/BookmarkButton';
import { EmptyState, ErrorState, Pagination, SkeletonCard } from '../components/UiStates';
import { useDebouncedValue } from '../hooks/useDebouncedValue';

export function QuestionsPage() {
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState('');
  const [difficulty, setDifficulty] = useState<QuestionDifficulty | ''>('');
  const [page, setPage] = useState(0);
  const debouncedSearch = useDebouncedValue(search, 300);

  const categoriesQuery = useQuery({
    queryKey: ['questions', 'categories'],
    queryFn: api.questions.categories,
    staleTime: 10 * 60_000,
  });

  const questionsQuery = useQuery({
    queryKey: ['questions', 'list', debouncedSearch, category, difficulty, page],
    queryFn: () => api.questions.list({ q: debouncedSearch, category, difficulty, page, size: 12 }),
  });

  const resetFilters = () => {
    setSearch('');
    setCategory('');
    setDifficulty('');
    setPage(0);
  };

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>Question Bank</h1>
          <p>Browse HR questions, bookmark favorites, and launch focused Training Mode drills.</p>
        </div>
      </div>

      <div className="card stack">
        <div className="grid-3">
          <div className="field">
            <label htmlFor="q-search">Search questions</label>
            <input
              id="q-search"
              type="search"
              placeholder="e.g. deadline, conflict, initiative…"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setPage(0);
              }}
            />
          </div>
          <div className="field">
            <label htmlFor="q-difficulty">Difficulty</label>
            <select
              id="q-difficulty"
              value={difficulty}
              onChange={(e) => {
                setDifficulty(e.target.value as QuestionDifficulty | '');
                setPage(0);
              }}
            >
              <option value="">All difficulties</option>
              <option value="EASY">Easy</option>
              <option value="MEDIUM">Medium</option>
              <option value="HARD">Hard</option>
            </select>
          </div>
          <div className="field" style={{ justifyContent: 'flex-end' }}>
            <button type="button" className="btn btn-secondary" onClick={resetFilters}>Clear filters</button>
          </div>
        </div>

        <div className="chips" role="group" aria-label="Filter by category">
          <button
            type="button"
            className={`chip ${category === '' ? 'active' : ''}`}
            onClick={() => { setCategory(''); setPage(0); }}
          >
            All categories
          </button>
          {(categoriesQuery.data ?? []).map((cat) => (
            <button
              key={cat.category}
              type="button"
              className={`chip ${category === cat.category ? 'active' : ''}`}
              onClick={() => { setCategory(cat.category); setPage(0); }}
            >
              {cat.category} ({cat.count})
            </button>
          ))}
        </div>
      </div>

      {questionsQuery.isLoading ? (
        <div className="grid-2">
          <SkeletonCard lines={3} />
          <SkeletonCard lines={3} />
          <SkeletonCard lines={3} />
          <SkeletonCard lines={3} />
        </div>
      ) : questionsQuery.isError ? (
        <ErrorState message="Could not load questions." onRetry={() => questionsQuery.refetch()} />
      ) : questionsQuery.data!.items.length === 0 ? (
        <EmptyState
          title="No questions match those filters"
          description="Try broadening your search or clearing the category/difficulty filters."
          action={<button type="button" className="btn btn-secondary" onClick={resetFilters}>Clear filters</button>}
        />
      ) : (
        <>
          <div className="grid-2">
            {questionsQuery.data!.items.map((q) => (
              <article key={q.id} className="card interactive stack" style={{ justifyContent: 'space-between' }}>
                <div className="stack" style={{ gap: 10 }}>
                  <div className="row-between" style={{ alignItems: 'flex-start' }}>
                    <div className="row">
                      <span className="badge badge-primary">{q.category}</span>
                      <span className="badge badge-neutral">{q.difficulty}</span>
                    </div>
                    <BookmarkButton type="QUESTION" targetId={q.id} label="question" />
                  </div>
                  <h3 style={{ margin: 0, fontSize: 16, lineHeight: 1.4 }}>{q.questionText}</h3>
                  {q.evaluationHint && <p className="field-hint">{q.evaluationHint}</p>}
                </div>
                <div className="row-between">
                  <div className="row">
                    {q.tags.slice(0, 3).map((tag) => (
                      <span key={tag} className="badge badge-neutral">#{tag}</span>
                    ))}
                  </div>
                  <Link className="btn btn-primary btn-sm" to={`/training?questionId=${q.id}`}>
                    Practice
                  </Link>
                </div>
              </article>
            ))}
          </div>
          <Pagination
            page={questionsQuery.data!.page}
            totalPages={questionsQuery.data!.totalPages}
            totalItems={questionsQuery.data!.totalItems}
            onPageChange={setPage}
          />
        </>
      )}
    </div>
  );
}
