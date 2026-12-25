import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../api/endpoints';
import type { BookmarkKeysDto, BookmarkType } from '../api/types';
import { useToast } from '../components/ToastProvider';

const EMPTY_KEYS: BookmarkKeysDto = { questions: {}, turns: {}, attempts: {} };

function bucketFor(type: BookmarkType): keyof BookmarkKeysDto {
  return type === 'QUESTION' ? 'questions' : type === 'TURN' ? 'turns' : 'attempts';
}

export function useBookmarks() {
  const queryClient = useQueryClient();
  const { pushToast } = useToast();

  const keysQuery = useQuery({
    queryKey: ['bookmarks', 'keys'],
    queryFn: api.bookmarks.keys,
    staleTime: 60_000,
  });

  const keys = keysQuery.data ?? EMPTY_KEYS;

  const toggleMutation = useMutation({
    mutationFn: async (vars: { type: BookmarkType; targetId: string; existingBookmarkId?: string }) => {
      if (vars.existingBookmarkId && !vars.existingBookmarkId.startsWith('temp-')) {
        await api.bookmarks.remove(vars.existingBookmarkId);
        return { action: 'removed' as const, type: vars.type, targetId: vars.targetId };
      }
      const body =
        vars.type === 'QUESTION'
          ? { questionId: vars.targetId }
          : vars.type === 'TURN'
            ? { turnId: vars.targetId }
            : { attemptId: vars.targetId };
      const created = await api.bookmarks.create(body);
      return { action: 'added' as const, type: vars.type, targetId: vars.targetId, bookmarkId: created.id };
    },
    onMutate: async (vars) => {
      await queryClient.cancelQueries({ queryKey: ['bookmarks', 'keys'] });
      const previous = queryClient.getQueryData<BookmarkKeysDto>(['bookmarks', 'keys']) ?? EMPTY_KEYS;
      const bucket = bucketFor(vars.type);
      const nextBucket = { ...previous[bucket] };

      if (vars.existingBookmarkId) {
        delete nextBucket[vars.targetId];
      } else {
        nextBucket[vars.targetId] = `temp-${vars.targetId}`;
      }

      queryClient.setQueryData<BookmarkKeysDto>(['bookmarks', 'keys'], {
        ...previous,
        [bucket]: nextBucket,
      });

      return { previous };
    },
    onError: (_error, _vars, context) => {
      if (context?.previous) {
        queryClient.setQueryData(['bookmarks', 'keys'], context.previous);
      }
      pushToast('Could not update bookmark. Changes were rolled back.', 'error');
    },
    onSuccess: (result) => {
      if (result.action === 'added') {
        const current = queryClient.getQueryData<BookmarkKeysDto>(['bookmarks', 'keys']) ?? EMPTY_KEYS;
        const bucket = bucketFor(result.type);
        queryClient.setQueryData<BookmarkKeysDto>(['bookmarks', 'keys'], {
          ...current,
          [bucket]: { ...current[bucket], [result.targetId]: result.bookmarkId },
        });
      }
    },
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: ['bookmarks'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    },
  });

  function getBookmarkId(type: BookmarkType, targetId: string): string | undefined {
    return keys[bucketFor(type)][targetId];
  }

  function toggleBookmark(type: BookmarkType, targetId: string) {
    const existingBookmarkId = getBookmarkId(type, targetId);
    toggleMutation.mutate({ type, targetId, existingBookmarkId });
  }

  return { keys, getBookmarkId, toggleBookmark, isPending: toggleMutation.isPending };
}
