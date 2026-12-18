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

/** 全站统一分页响应结构：与后端 PageResult<T> 对齐。 */
export type PageResult<T> = {
  items: T[];
  total: number;
  page: number;
  size: number;
};
