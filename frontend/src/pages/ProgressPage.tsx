import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getProgress } from '../api/progress';
import type { Progress } from '../api/types';
import { ErrorBanner } from '../components/ErrorBanner';
import { ScoreBar } from '../components/ScoreBar';
import { errorMessage, formatDate } from '../utils/format';

export function ProgressPage() {
  const [progress, setProgress] = useState<Progress | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    getProgress()
      .then((result) => {
        if (!cancelled) {
          setProgress(result);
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
  }, [reloadKey]);

  if (loading && !progress) {
    return <p className="page-loading">Loading your progress...</p>;
  }

  if (error && !progress) {
    return <ErrorBanner message={error} onRetry={() => setReloadKey((key) => key + 1)} />;
  }

  if (!progress) {
    return null;
  }

  if (progress.totalAttempts === 0) {
    return (
      <section>
        <div className="page-head">
          <h1>Your progress</h1>
          <p className="muted">See how your answers improve over time.</p>
        </div>
        <div className="card empty-state">
          <h2>No attempts yet</h2>
          <p className="muted">Answer your first question to see your scores and your trend.</p>
          <Link className="btn btn-primary" to="/">
            Pick a question
          </Link>
        </div>
      </section>
    );
  }

  const { averageScores, byCategory, recentTrend, totalAttempts } = progress;
  const trendSummary = recentTrend
    .map((point) => `${formatDate(point.createdAt)}: ${point.overallScore.toFixed(1)} of 10`)
    .join('; ');

  return (
    <section>
      <div className="page-head">
        <h1>Your progress</h1>
        <p className="muted">See how your answers improve over time.</p>
      </div>

      {error && <ErrorBanner message={error} onRetry={() => setReloadKey((key) => key + 1)} />}

      <div className="stats-grid">
        <div className="card stat">
          <span className="stat-number">{totalAttempts}</span>
          <span className="stat-label">Attempts</span>
        </div>
        <div className="card stat">
          <span className="stat-number">{averageScores.overall.toFixed(1)}</span>
          <span className="stat-label">Overall average</span>
        </div>
        <div className="card stat">
          <span className="stat-number">{averageScores.clarity.toFixed(1)}</span>
          <span className="stat-label">Clarity</span>
        </div>
        <div className="card stat">
          <span className="stat-number">{averageScores.structure.toFixed(1)}</span>
          <span className="stat-label">Structure</span>
        </div>
        <div className="card stat">
          <span className="stat-number">{averageScores.length.toFixed(1)}</span>
          <span className="stat-label">Length</span>
        </div>
      </div>

      <div className="card progress-section">
        <h2>Score trend</h2>
        <p className="muted small">
          Your overall score for your last {recentTrend.length} attempt{recentTrend.length === 1 ? '' : 's'}, oldest
          first. Each bar is out of 10.
        </p>
        <div className="trend-chart" role="img" aria-label={`Score trend, oldest first: ${trendSummary}`}>
          {recentTrend.map((point) => (
            <div
              key={point.attemptId}
              className="trend-col"
              title={`${formatDate(point.createdAt)}: ${point.overallScore.toFixed(1)} / 10`}
            >
              <span className="trend-value">{point.overallScore.toFixed(1)}</span>
              <div className="trend-bar" style={{ height: `${Math.max(4, Math.min(10, point.overallScore) * 10)}px` }} />
            </div>
          ))}
        </div>
        <div className="trend-axis muted small">
          <span>oldest</span>
          <span>newest</span>
        </div>
      </div>

      <h2 className="section-title">Scores by category</h2>
      <div className="category-grid">
        {byCategory.map((category) => (
          <div key={category.category} className="card category-card">
            <div className="category-head">
              <h3>{category.category}</h3>
              <span className="pill">
                {category.attempts} attempt{category.attempts === 1 ? '' : 's'}
              </span>
            </div>
            <div className="scores">
              <ScoreBar label="Clarity" score={category.clarity} decimal />
              <ScoreBar label="Structure" score={category.structure} decimal />
              <ScoreBar label="Length" score={category.length} decimal />
              <ScoreBar label="Overall" score={category.overall} decimal />
            </div>
          </div>
        ))}
      </div>
    </section>
  );
}
