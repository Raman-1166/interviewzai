import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { listCategories, listQuestions } from '../api/questions';
import type { Category, Question } from '../api/types';
import { ErrorBanner } from '../components/ErrorBanner';
import { errorMessage } from '../utils/format';

export function QuestionsPage() {
  const [categories, setCategories] = useState<Category[]>([]);
  const [selected, setSelected] = useState('');
  const [questions, setQuestions] = useState<Question[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    listCategories()
      .then((list) => {
        if (!cancelled) {
          setCategories(list);
        }
      })
      .catch(() => {
        // The chips are optional. The question list below shows its own error.
      });
    return () => {
      cancelled = true;
    };
  }, [reloadKey]);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    listQuestions(selected || undefined)
      .then((list) => {
        if (!cancelled) {
          setQuestions(list);
        }
      })
      .catch((e) => {
        if (!cancelled) {
          setError(errorMessage(e));
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [selected, reloadKey]);

  const totalCount = categories.reduce((sum, category) => sum + category.count, 0);

  return (
    <section>
      <div className="page-head">
        <h1>Practise questions</h1>
        <p className="muted">Pick a question. Type your answer. Get feedback on clarity, structure and length.</p>
      </div>

      <div className="chips" role="group" aria-label="Filter by category">
        <button
          type="button"
          className={`chip ${selected === '' ? 'chip-active' : ''}`}
          aria-pressed={selected === ''}
          onClick={() => setSelected('')}
        >
          All <span className="chip-count">{totalCount}</span>
        </button>
        {categories.map((category) => (
          <button
            key={category.name}
            type="button"
            className={`chip ${selected === category.name ? 'chip-active' : ''}`}
            aria-pressed={selected === category.name}
            onClick={() => setSelected(category.name)}
          >
            {category.name} <span className="chip-count">{category.count}</span>
          </button>
        ))}
      </div>

      {error && <ErrorBanner message={error} onRetry={() => setReloadKey((key) => key + 1)} />}

      {loading ? (
        <p className="page-loading">Loading questions...</p>
      ) : questions.length === 0 && !error ? (
        <p className="muted">No questions found in this category.</p>
      ) : (
        <ul className="question-grid">
          {questions.map((question) => (
            <li key={question.id} className="card question-card">
              <span className="badge">{question.category}</span>
              <h2 className="question-text">{question.questionText}</h2>
              <Link
                className="btn btn-primary"
                to={`/practice/${question.id}`}
                state={{ question }}
              >
                Practise this question
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
