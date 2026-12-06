export function pageAfterDeletingItem(page: number, total: number, pageSize: number): number {
  const remainingTotal = Math.max(0, total - 1);
  const lastPage = Math.max(1, Math.ceil(remainingTotal / pageSize));
  return Math.min(page, lastPage);
}
