import { useEffect, useState, type FormEvent } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { ApiError } from '../api/client';
import { createAttempt } from '../api/attempts';
import { listQuestions } from '../api/questions';
import type { Attempt, Question } from '../api/types';
import { ErrorBanner } from '../components/ErrorBanner';
import { FeedbackCard } from '../components/FeedbackCard';
import { errorMessage } from '../utils/format';

const MIN_ANSWER = 20;
const MAX_ANSWER = 5000;

export function PracticePage() {
  const { questionId } = useParams();
  const location = useLocation();
  const id = Number(questionId);
  const stateQuestion = (location.state as { question?: Question } | null)?.question;
  const initialQuestion = stateQuestion && stateQuestion.id === id ? stateQuestion : null;

  const [question, setQuestion] = useState<Question | null>(initialQuestion);
  const [questionError, setQuestionError] = useState<string | null>(null);
  const [loadingQuestion, setLoadingQuestion] = useState(initialQuestion === null);

  const [answer, setAnswer] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState<Attempt | null>(null);

  useEffect(() => {
    if (question) {
      return;
    }
    if (!Number.isFinite(id)) {
      setQuestionError('This question does not exist.');
      setLoadingQuestion(false);
      return;
    }
    let cancelled = false;
    listQuestions()
      .then((list) => {
        if (cancelled) {
          return;
        }
        const found = list.find((item) => item.id === id) ?? null;
        setQuestion(found);
        if (!found) {
          setQuestionError('This question does not exist.');
        }
      })
      .catch((e) => {
        if (!cancelled) {
          setQuestionError(errorMessage(e));
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoadingQuestion(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [id, question]);

  const trimmedLength = answer.trim().length;

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    setFieldError(null);

    if (trimmedLength < MIN_ANSWER) {
      setFieldError(`Answer must have at least ${MIN_ANSWER} characters.`);
      return;
    }
    if (trimmedLength > MAX_ANSWER) {
      setFieldError(`Answer must be at most ${MAX_ANSWER} characters.`);
      return;
    }

    setSubmitting(true);
    try {
      const result = await createAttempt(id, answer.trim());
      setAttempt(result);
      window.scrollTo({ top: 0, behavior: 'smooth' });
    } catch (e) {
      if (e instanceof ApiError) {
        setError(e.message);
        if (e.fieldErrors.answer) {
          setFieldError(e.fieldErrors.answer);
        }
      } else {
        setError('Something went wrong. Try again.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  function handleAnswerAgain() {
    setAttempt(null);
    setAnswer('');
    setError(null);
    setFieldError(null);
  }

  if (loadingQuestion) {
    return <p className="page-loading">Loading question...</p>;
  }

  if (questionError || !question) {
    return (
      <section>
        <ErrorBanner message={questionError ?? 'This question does not exist.'} />
        <Link className="btn btn-ghost" to="/">
          Back to questions
        </Link>
      </section>
    );
  }

  return (
    <section>
      <div className="practice-top">
        <Link className="back-link" to="/">
          &larr; All questions
        </Link>
      </div>

      <div className="card question-banner">
        <span className="badge">{question.category}</span>
        <h1>{question.questionText}</h1>
      </div>

      {attempt ? (
        <div className="practice-result">
          <div className="success-banner" role="status">
            Your attempt is saved. Here is your feedback.
          </div>
          <FeedbackCard attempt={attempt} />
          <div className="practice-actions">
            <button type="button" className="btn btn-primary" onClick={handleAnswerAgain}>
              Answer again
            </button>
            <Link className="btn btn-ghost" to="/history">
              View history
            </Link>
            <Link className="btn btn-ghost" to="/">
              More questions
            </Link>
          </div>
        </div>
      ) : (
        <form className="card answer-form" onSubmit={(event) => void handleSubmit(event)} noValidate>
          <div className="field">
            <label htmlFor="answer">Your answer</label>
            <textarea
              id="answer"
              rows={8}
              value={answer}
              readOnly={submitting}
              onChange={(event) => setAnswer(event.target.value)}
              placeholder="Type your answer as you would say it in the interview. A good answer takes 30 to 60 seconds to speak."
              aria-describedby="answer-help"
              aria-invalid={fieldError ? true : undefined}
            />
            <div className="field-row" id="answer-help">
              <span className="muted small">Between {MIN_ANSWER} and {MAX_ANSWER} characters.</span>
              <span className={`char-count small ${trimmedLength > MAX_ANSWER ? 'char-over' : ''}`}>
                {trimmedLength} / {MAX_ANSWER}
              </span>
            </div>
            {fieldError && <span className="field-error">{fieldError}</span>}
          </div>

          {error && <ErrorBanner message={error} />}

          <button type="submit" className="btn btn-primary" disabled={submitting}>
            {submitting ? 'Checking your answer...' : 'Get feedback'}
          </button>
        </form>
      )}
    </section>
  );
}
