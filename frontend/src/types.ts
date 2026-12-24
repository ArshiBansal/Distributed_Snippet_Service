export type Visibility = "PUBLIC" | "UNLISTED" | "PRIVATE";

export interface Account {
  id: number;
  username: string;
}

export type WorkspaceRole = "OWNER" | "EDITOR" | "VIEWER";

export interface Workspace {
  id: number;
  name: string;
  role: WorkspaceRole;
  owned: boolean;
}

export interface WorkspaceMember {
  accountId: number;
  username: string;
  role: WorkspaceRole;
}

export interface WorkspaceInvitation {
  id: number;
  workspaceId: number;
  workspaceName: string;
  inviteeUsername: string;
  invitedByUsername: string | null;
  role: Exclude<WorkspaceRole, "OWNER">;
  createdAt: string;
  expiresAt: string;
}

export interface WorkspaceActivity {
  id: number;
  actorUsername: string;
  details: string;
  createdAt: string;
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
