import type { BookmarkType } from '../api/types';
import { useBookmarks } from '../hooks/useBookmarks';

export function BookmarkButton({
  type,
  targetId,
  label = 'Bookmark',
}: {
  type: BookmarkType;
  targetId: string;
  label?: string;
}) {
  const { getBookmarkId, toggleBookmark } = useBookmarks();
  const isSaved = Boolean(getBookmarkId(type, targetId));

  return (
    <button
      type="button"
      className={`bookmark-btn ${isSaved ? 'saved' : ''}`}
      aria-pressed={isSaved}
      aria-label={isSaved ? `Remove ${label.toLowerCase()} bookmark` : `Save ${label.toLowerCase()} bookmark`}
      title={isSaved ? 'Bookmarked' : 'Bookmark'}
      onClick={() => toggleBookmark(type, targetId)}
    >
      <svg width="16" height="16" viewBox="0 0 24 24" fill={isSaved ? 'currentColor' : 'none'} stroke="currentColor" strokeWidth="2" aria-hidden="true">
        <path d="M19 21l-7-5-7 5V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2z" />
      </svg>
    </button>
  );
}
