export type User = {
  id: number;
  username: string;
  displayName: string;
  role: string;
  workspaceId: number;
};

export type LoginResult = {
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
  user: User;
};

export type Session = {
  id: number;
  title: string;
  createdAt: string;
  updatedAt: string;
};

export type Message = {
  id: number;
  role: string;
  content: string;
  runId: number | null;
  createdAt: string;
};

export type SessionDetail = {
  session: Session;
  messages: Message[];
};

export type Skill = {
  key: string;
  name: string;
  description: string;
};

export type FileView = {
  id: number;
  name: string;
  mimeType?: string;
  size?: number;
};
