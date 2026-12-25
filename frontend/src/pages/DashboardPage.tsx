import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { api } from '../api/endpoints';
import { DemoScoreBadge, EmptyState, ErrorState, ScoreBar, SkeletonCard } from '../components/UiStates';

export function DashboardPage() {
  const query = useQuery({
    queryKey: ['dashboard', 'summary'],
    queryFn: api.dashboard.summary,
  });

  if (query.isLoading) {
    return (
      <div className="stack">
        <div className="grid-4">
          <SkeletonCard lines={1} />
          <SkeletonCard lines={1} />
          <SkeletonCard lines={1} />
          <SkeletonCard lines={1} />
        </div>
        <div className="grid-2">
          <SkeletonCard lines={5} />
          <SkeletonCard lines={5} />
        </div>
      </div>
    );
  }

  if (query.isError) {
    return <ErrorState message="Could not load dashboard metrics." onRetry={() => query.refetch()} />;
  }

  const data = query.data!;

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>Dashboard</h1>
          <p>Track your interview readiness, score trends, and focus areas.</p>
        </div>
        <div className="row">
          <Link className="btn btn-secondary" to="/resumes">Manage Resume</Link>
          <Link className="btn btn-primary" to="/interviews">Start Interview</Link>
        </div>
      </div>

      {data.containsDemoScores && (
        <div className="banner banner-warning">
          <div className="row">
            <DemoScoreBadge />
            <span>Some scores below were produced by the built-in mock AI provider for demo purposes.</span>
          </div>
        </div>
      )}

      <div className="grid-4">
        <div className="card kpi-card">
          <span className="kpi-label">Completed Interviews</span>
          <span className="kpi-value tabular">{data.completedInterviews}</span>
        </div>
        <div className="card kpi-card">
          <span className="kpi-label">Training Attempts</span>
          <span className="kpi-value tabular">{data.totalPracticeAttempts}</span>
        </div>
        <div className="card kpi-card">
          <span className="kpi-label">Average Overall Score</span>
          <span className="kpi-value tabular">
            {data.averages.overall != null ? `${data.averages.overall.toFixed(1)}/10` : '—'}
          </span>
        </div>
        <div className="card kpi-card">
          <span className="kpi-label">Bookmarks</span>
          <span className="kpi-value tabular">{data.bookmarkedCount}</span>
        </div>
      </div>

      {data.totalEvaluations === 0 ? (
        <EmptyState
          title="No evaluated answers yet"
          description="Upload your resume and run a 10–12 question mock interview, or practice a single question in Training Mode."
          action={<Link className="btn btn-primary" to="/training">Practice First Question</Link>}
        />
      ) : (
        <div className="grid-2">
          <div className="card stack">
            <div className="row-between">
              <h2 style={{ margin: 0 }}>5-Dimension Averages</h2>
              {data.weakestDimension && (
                <span className="badge badge-warning">Focus: {data.weakestDimension}</span>
              )}
            </div>
            <div>
              <ScoreBar label="Relevance" value={data.averages.relevance ?? null} />
              <ScoreBar label="Clarity" value={data.averages.clarity ?? null} />
              <ScoreBar label="Structure (STAR)" value={data.averages.structure ?? null} />
              <ScoreBar label="Length" value={data.averages.length ?? null} />
              <ScoreBar label="Resume Consistency" value={data.averages.resumeConsistency ?? null} />
            </div>
            <div className="row-between">
              <span className="field-hint">
                Strongest: <strong>{data.strongestDimension ?? '—'}</strong>
              </span>
              <Link className="btn btn-secondary btn-sm" to="/training">Drill Weak Area</Link>
            </div>
          </div>

          <div className="card stack">
            <h2 style={{ margin: 0 }}>Recent Score Trend</h2>
            <TrendChart points={[...data.recentTrend].reverse()} />
          </div>
        </div>
      )}

      <div className="grid-2">
        <div className="card stack">
          <h2 style={{ margin: 0 }}>Resume Readiness</h2>
          {data.hasActiveResume ? (
            <div className="row-between">
              <div>
                <p style={{ margin: '0 0 4px', fontWeight: 600 }}>Active Resume ({data.activeResumeStatus})</p>
                <p className="field-hint">
                  {data.activeResumeSkillCount} skills · {data.activeResumeProjectCount} projects ready for tailored questions
                </p>
              </div>
              <Link className="btn btn-secondary btn-sm" to="/resumes">Edit Profile</Link>
            </div>
          ) : (
            <div className="row-between">
              <span style={{ color: 'var(--text-muted)', fontSize: 14 }}>
                No active resume uploaded yet. Add one to unlock resume-grounded questions.
              </span>
              <Link className="btn btn-primary btn-sm" to="/resumes">Upload Resume</Link>
            </div>
          )}
        </div>

        <div className="card stack">
          <h2 style={{ margin: 0 }}>Scores by Category</h2>
          {data.categoryScores.length === 0 ? (
            <p className="field-hint">Category averages appear once you evaluate answers.</p>
          ) : (
            <div>
              {data.categoryScores.slice(0, 6).map((c) => (
                <ScoreBar key={c.category} label={`${c.category} (${c.count})`} value={c.avgOverall} />
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

function TrendChart({
  points,
}: {
  points: Array<{ label: string; overallScore: number; type: string }>;
}) {
  if (points.length === 0) {
    return <p className="field-hint">Complete an interview or training attempt to see your trend.</p>;
  }
  const w = 480;
  const h = 180;
  const pad = 28;
  const stepX = points.length > 1 ? (w - pad * 2) / (points.length - 1) : 0;
  const toY = (score: number) => h - pad - ((Math.max(1, Math.min(10, score)) - 1) / 9) * (h - pad * 2);

  const coords = points.map((p, i) => ({
    x: points.length === 1 ? w / 2 : pad + i * stepX,
    y: toY(p.overallScore),
    ...p,
  }));
  const path = coords.map((c, i) => `${i === 0 ? 'M' : 'L'} ${c.x} ${c.y}`).join(' ');

  return (
    <svg
      viewBox={`0 0 ${w} ${h}`}
      width="100%"
      style={{ display: 'block', aspectRatio: '480 / 180' }}
      role="img"
      aria-label={`Score trend across last ${points.length} attempts`}
    >
      {[2, 5, 8, 10].map((tick) => (
        <g key={tick}>
          <line x1={pad} y1={toY(tick)} x2={w - pad} y2={toY(tick)} stroke="#e2e6f0" strokeDasharray="4 4" />
          <text x={8} y={toY(tick) + 4} fontSize="11" fill="#64748b">{tick}</text>
        </g>
      ))}
      {points.length > 1 && <path d={path} fill="none" stroke="#4338ca" strokeWidth="2.5" strokeLinejoin="round" />}
      {coords.map((c, idx) => (
        <circle key={idx} cx={c.x} cy={c.y} r="4.5" fill={c.type === 'INTERVIEW' ? '#4338ca' : '#059669'}>
          <title>{`${c.label}: ${c.overallScore.toFixed(2)}/10 (${c.type})`}</title>
        </circle>
      ))}
    </svg>
  );
}
