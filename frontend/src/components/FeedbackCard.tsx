import type { Attempt } from '../api/types';
import { formatDate } from '../utils/format';
import { ScoreBar } from './ScoreBar';

interface FeedbackCardProps {
  attempt: Attempt;
}

export function FeedbackCard({ attempt }: FeedbackCardProps) {
  const paragraphs = attempt.betterAnswer.split('\n\n').filter((part) => part.trim() !== '');

  return (
    <article className="card feedback-card">
      <header className="feedback-head">
        <div>
          <span className="badge">{attempt.category}</span>
          <h3>{attempt.questionText}</h3>
        </div>
        <div className="overall" aria-label={`Average score ${attempt.averageScore.toFixed(1)} out of 10`}>
          <span className="overall-number">{attempt.averageScore.toFixed(1)}</span>
          <span className="overall-label">average / 10</span>
        </div>
      </header>

      <div className="scores">
        <ScoreBar label="Clarity" score={attempt.clarityScore} />
        <ScoreBar label="Structure" score={attempt.structureScore} />
        <ScoreBar label="Length" score={attempt.lengthScore} />
      </div>

      <section>
        <h4>Your answer</h4>
        <p className="answer-text">{attempt.answerText}</p>
      </section>

      <section>
        <h4>Suggestions</h4>
        <ul className="suggestions">
          {attempt.suggestions.map((suggestion, index) => (
            <li key={index}>{suggestion}</li>
          ))}
        </ul>
      </section>

      <section>
        <h4>
          Better answer <span className="hint">uses only facts from your answer</span>
        </h4>
        <div className="better-answer">
          {paragraphs.map((paragraph, index) => (
            <p key={index}>{paragraph}</p>
          ))}
        </div>
      </section>

      <footer className="feedback-foot muted small">
        {formatDate(attempt.createdAt)} &middot; feedback engine: {attempt.provider}
      </footer>
    </article>
  );
}
