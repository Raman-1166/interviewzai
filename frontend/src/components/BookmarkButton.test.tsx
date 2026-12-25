import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { BookmarkButton } from './BookmarkButton';
import { ToastProvider } from './ToastProvider';

const createMock = vi.fn();
const removeMock = vi.fn();
const keysMock = vi.fn();

vi.mock('../api/endpoints', () => ({
  api: {
    bookmarks: {
      keys: () => keysMock(),
      create: (body: unknown) => createMock(body),
      remove: (id: string) => removeMock(id),
    },
  },
}));

describe('BookmarkButton optimistic UI with rollback', () => {
  it('flips aria-pressed optimistically then rolls back with toast on API failure', async () => {
    keysMock.mockResolvedValue({ questions: {}, turns: {}, attempts: {} });
    let rejectCreate!: (reason?: unknown) => void;
    createMock.mockReturnValue(new Promise((_res, rej) => { rejectCreate = rej; }));

    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <ToastProvider>
          <BookmarkButton type="QUESTION" targetId="q-1" label="question" />
        </ToastProvider>
      </QueryClientProvider>,
    );

    const btn = await screen.findByRole('button', { name: /save question bookmark/i });
    expect(btn).toHaveAttribute('aria-pressed', 'false');

    await userEvent.click(btn);

    // Optimistically flipped before server responds
    await waitFor(() => expect(btn).toHaveAttribute('aria-pressed', 'true'));

    // Reject API call -> must roll back and show error toast
    rejectCreate(new Error('network error'));
    await waitFor(() => expect(btn).toHaveAttribute('aria-pressed', 'false'));
    expect(await screen.findByText(/rolled back/i)).toBeInTheDocument();
  });
});
