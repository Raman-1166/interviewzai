interface ScoreBarProps {
  label: string;
  score: number;
  /** Pass true for averages, which can have one decimal. */
  decimal?: boolean;
}

export function ScoreBar({ label, score, decimal = false }: ScoreBarProps) {
  const clamped = Math.max(0, Math.min(10, score));
  const tone = clamped >= 8 ? 'good' : clamped >= 5 ? 'ok' : 'low';
  const shown = decimal ? score.toFixed(1) : String(score);

  return (
    <div className="score-row">
      <div className="score-top">
        <span className="score-label">{label}</span>
        <span className="score-value">{shown}/10</span>
      </div>
      <div className="score-track" role="img" aria-label={`${label}: ${shown} out of 10`}>
        <div className={`score-fill score-${tone}`} style={{ width: `${clamped * 10}%` }} />
      </div>
    </div>
  );
}
