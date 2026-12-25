import { Link } from 'react-router-dom';
import type { EvaluationDto } from '../api/types';
import { DemoScoreBadge, ScoreBar } from './UiStates';

export function EvaluationCard({
  evaluation,
  retryTurnId,
}: {
  evaluation: EvaluationDto;
  retryTurnId?: string;
}) {
  return (
    <div className="card stack">
      <div className="row-between">
        <div className="row">
          <h3 style={{ margin: 0 }}>Score Breakdown</h3>
          {evaluation.isDemoScore && <DemoScoreBadge />}
        </div>
        <div className="row">
          <span className="badge badge-primary tabular" style={{ fontSize: 14, padding: '5px 12px' }}>
            Overall {evaluation.overallScore.toFixed(2)} / 10
          </span>
          {retryTurnId && (
            <Link className="btn btn-secondary btn-sm" to={`/training?sourceTurnId=${retryTurnId}`}>
              Retry in Training
            </Link>
          )}
        </div>
      </div>

      <div>
        <ScoreBar label="Relevance" value={evaluation.relevanceScore} />
        <ScoreBar label="Clarity" value={evaluation.clarityScore} />
        <ScoreBar label="Structure (STAR)" value={evaluation.structureScore} />
        <ScoreBar label="Length" value={evaluation.lengthScore} />
        <ScoreBar
          label="Resume Consistency"
          value={evaluation.resumeConsistencyScore ?? null}
        />
      </div>

      {evaluation.consistencyNotes && (
        <p className="field-hint">{evaluation.consistencyNotes}</p>
      )}

      {evaluation.missingStarParts.length > 0 && (
        <div className="row">
          <span style={{ fontSize: 13, fontWeight: 600 }}>Missing STAR parts:</span>
          {evaluation.missingStarParts.map((part) => (
            <span key={part} className="badge badge-warning">{part}</span>
          ))}
        </div>
      )}

      <div className="grid-2">
        <div>
          <h3 style={{ fontSize: 14, marginBottom: 6 }}>Strengths</h3>
          <ul style={{ margin: 0, paddingLeft: 18, fontSize: 14 }}>
            {evaluation.strengths.map((s, i) => <li key={i}>{s}</li>)}
          </ul>
        </div>
        <div>
          <h3 style={{ fontSize: 14, marginBottom: 6 }}>Improvement Tips</h3>
          <ul style={{ margin: 0, paddingLeft: 18, fontSize: 14 }}>
            {evaluation.improvementTips.map((t, i) => <li key={i}>{t}</li>)}
          </ul>
        </div>
      </div>

      <div style={{ background: 'var(--surface-subtle)', borderRadius: 8, padding: 14 }}>
        <div className="row-between" style={{ marginBottom: 6 }}>
          <strong style={{ fontSize: 13 }}>Suggested Stronger Structure (using your facts)</strong>
          <span className="field-hint">{evaluation.aiProvider}</span>
        </div>
        <p style={{ margin: 0, whiteSpace: 'pre-line', fontSize: 14 }}>{evaluation.betterAnswer}</p>
      </div>
    </div>
  );
}
