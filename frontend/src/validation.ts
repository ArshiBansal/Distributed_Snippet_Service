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
  if (draft.password && (new TextEncoder().encode(draft.password).length < 4 || new TextEncoder().encode(draft.password).length > 72)) {
    return "Snippet passwords must be 4 to 72 UTF-8 bytes.";
  }
  const tags = [...new Set(draft.tags.split(",").map((tag) => tag.trim().toLowerCase()).filter(Boolean))];
  if (tags.length > 12 || tags.some((tag) => !/^[a-zA-Z0-9][a-zA-Z0-9 _-]{0,23}$/.test(tag))) {
    return "Use up to 12 tags, each starting with a letter or number and containing only letters, numbers, spaces, _ or - (24 characters max).";
  }
  return null;
}
