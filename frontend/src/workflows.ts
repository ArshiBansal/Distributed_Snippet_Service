import type { SnippetDraft } from "./types";

export function prepareSnippetSave(
  editingId: string | null,
  editingWorkspaceId: number | null,
  selectedWorkspaceId: number | null,
  draft: SnippetDraft,
): { workspaceId: number | null; draft: SnippetDraft } {
  const workspaceId = editingId === null ? selectedWorkspaceId : editingWorkspaceId;
  return {
    workspaceId,
    draft: workspaceId === null ? draft : { ...draft, visibility: "PRIVATE" },
  };
}
