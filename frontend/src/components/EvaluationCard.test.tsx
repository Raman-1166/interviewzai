import { MemoryRouter } from 'react-router-dom';
import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { EvaluationCard } from './EvaluationCard';

const baseEval = {
  id: 'e-1',
  relevanceScore: 8,
  clarityScore: 7,
  structureScore: 6,
  lengthScore: 9,
  resumeConsistencyScore: null,
  overallScore: 7.45,
  isDemoScore: true,
  strengths: ['Clear pacing'],
  improvementTips: ['Add a measurable result'],
  missingStarParts: ['RESULT'],
  consistencyNotes: 'No resume attached.',
  betterAnswer: 'Improved answer.',
  aiProvider: 'mock',
  createdAt: '2026-12-25T10:00:00Z',
};

describe('EvaluationCard', () => {
  it('labels mock scores as Demo Score and displays N/A when no resume consistency score', () => {
    render(
      <MemoryRouter>
        <EvaluationCard evaluation={baseEval} retryTurnId="turn-99" />
      </MemoryRouter>,
    );

    expect(screen.getByText(/Demo Score \(Mock AI\)/i)).toBeInTheDocument();
    expect(screen.getByText('N/A')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /retry in training/i })).toHaveAttribute(
      'href',
      '/training?sourceTurnId=turn-99',
    );
  });

  it('omits Demo Score badge for live AI evaluations', () => {
    render(
      <MemoryRouter>
        <EvaluationCard evaluation={{ ...baseEval, isDemoScore: false, resumeConsistencyScore: 9, aiProvider: 'openai-compatible' }} />
      </MemoryRouter>,
    );

    expect(screen.queryByText(/Demo Score/i)).not.toBeInTheDocument();
    expect(screen.queryByText('N/A')).not.toBeInTheDocument();
    expect(screen.getAllByText('9/10')).toHaveLength(2);
  });
});
