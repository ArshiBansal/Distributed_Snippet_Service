import type { SnippetDraft } from "./types";

export function validateDraft(draft: SnippetDraft): string | null {
  if (!draft.title.trim() || draft.title.trim().length > 120) {
    return "Title must contain 1 to 120 characters.";
  }
  if (!draft.content.trim()) return "Snippet content cannot be empty.";
  if (new TextEncoder().encode(draft.content).length > 100_000) {
    return "Snippet content must be 100 KB or smaller.";
  }
  if (!/^[A-Za-z0-9_+#.-]{1,32}$/.test(draft.language)) {
    return "Enter a valid language identifier.";
  }
  if (draft.password && (draft.password.length < 4 || new TextEncoder().encode(draft.password).length > 72)) {
    return "Snippet passwords must be 4 to 72 UTF-8 bytes.";
  }
  return null;
}
