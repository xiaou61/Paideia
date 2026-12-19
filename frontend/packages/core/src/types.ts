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
  agentProfileId: number | null;
  agentKind?: string;
  externalRuntimeId?: number | null;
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

export type Agent = {
  id: number;
  kind?: 'NATIVE' | 'EXTERNAL';
  runtimeId?: number | null;
  runtimeKey?: string | null;
  name: string;
  description: string;
  systemPrompt: string;
  modelProfileId: number | null;
  isDefault: boolean;
  enabled: boolean;
  icon: string;
  category: string;
  skillKeys: string[];
  protocol?: string | null;
  permissionMode?: string | null;
  sandboxMode?: string | null;
  runtimeKind?: string;
};

export type AgentTemplate = {
  key: string;
  name: string;
  icon: string;
  category: string;
  description: string;
  systemPrompt: string;
  skillKeys: string[];
};

export type SkillTemplate = {
  key: string;
  name: string;
  description: string;
  promptMd: string;
  installed: boolean;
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
