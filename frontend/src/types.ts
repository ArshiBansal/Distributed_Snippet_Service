export type Visibility = "PUBLIC" | "UNLISTED" | "PRIVATE";

export interface Account {
  id: number;
  username: string;
}

export interface SnippetSummary {
  id: string;
  title: string;
  language: string;
  visibility: Visibility;
  createdAt: string;
  updatedAt: string;
  expiresAt: string | null;
  version: number;
  hasPassword: boolean;
  tags: string[];
}

export interface Snippet extends SnippetSummary {
  content: string;
  isOwner: boolean;
  isFavorite: boolean;
}

export interface SnippetPage {
  items: SnippetSummary[];
  page: number;
  size: number;
  total: number;
}

export interface SnippetVersion {
  version: number;
  title: string;
  content: string;
  language: string;
  visibility: Visibility;
  createdAt: string;
}

export interface SnippetDraft {
  title: string;
  content: string;
  language: string;
  visibility: Visibility;
  password: string;
  expiresIn: string;
  clearPassword: boolean;
  tags: string;
}
