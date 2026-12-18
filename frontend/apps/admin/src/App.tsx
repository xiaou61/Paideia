import { ChangeEvent, FormEvent, useEffect, useState } from 'react';

type User = { id: number; username: string; displayName: string; role: string; workspaceId: number };

type ExtensionView = {
  id: string;
  name: string;
  version: string;
  kind: string;
  description: string;
  trustLevel: string;
  enabled: boolean;
  runtimeState: string;
  builtin: boolean;
};

type SlotView = {
  slot: string;
  currentExtensionId: string | null;
  options: { extensionId: string; name: string }[];
};

type AgentProfileView = {
  id: number;
  name: string;
  description: string;
  systemPrompt: string;
  modelProfileId: number | null;
  isDefault: boolean;
  enabled: boolean;
};

type LlmProfileView = {
  id: number;
  name: string;
  providerKind: string;
  baseUrl: string;
  model: string;
  isDefault: boolean;
  enabled: boolean;
  hasApiKey: boolean;
};

type SkillView = { key: string; name: string; description: string };

type MemberView = { id: number; username: string; displayName: string; role: string; workspaceId: number };

type RunAdminView = {
  id: number;
  sessionId: number;
  status: string;
  promptTokens: number | null;
  completionTokens: number | null;
  errorMessage: string | null;
  startedAt: string | null;
  finishedAt: string | null;
};

const TOKEN_KEY = 'plugento.accessToken';
type Tab = 'extensions' | 'slots' | 'models' | 'assistants' | 'skills' | 'members' | 'runs';

async function request<T>(path: string, token: string | null, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(init?.headers ?? {}),
    },
  });
  if (!response.ok) {
    let message = `请求失败（HTTP ${response.status}）`;
    try {
      const body = await response.json();
      if (body?.error) message = body.error;
    } catch {
      // 忽略
    }
    throw new Error(message);
  }
  if (response.status === 204) return undefined as T;
  return (await response.json()) as T;
}

export default function App() {
  const [token, setToken] = useState<string | null>(() => localStorage.getItem(TOKEN_KEY));
  const [user, setUser] = useState<User | null>(null);
  const [checking, setChecking] = useState(Boolean(token));
  const [username, setUsername] = useState('admin');
  const [password, setPassword] = useState('');
  const [tab, setTab] = useState<Tab>('extensions');
  const [error, setError] = useState('');

  const [extensions, setExtensions] = useState<ExtensionView[]>([]);
  const [slots, setSlots] = useState<SlotView[]>([]);
  const [llmProfiles, setLlmProfiles] = useState<LlmProfileView[]>([]);
  const [agents, setAgents] = useState<AgentProfileView[]>([]);
  const [skills, setSkills] = useState<SkillView[]>([]);
  const [members, setMembers] = useState<MemberView[]>([]);
  const [runs, setRuns] = useState<RunAdminView[]>([]);

  const [llmForm, setLlmForm] = useState({ name: '', baseUrl: '', model: '', apiKey: '', isDefault: false });
  const [agentForm, setAgentForm] = useState({ name: '', systemPrompt: '', isDefault: false });
  const [memberForm, setMemberForm] = useState({ username: '', password: '', displayName: '', role: 'MEMBER' });

  useEffect(() => {
    if (!token) {
      setChecking(false);
      return;
    }
    request<User>('/api/v1/auth/me', token)
      .then((me) => {
        if (me.role !== 'ADMIN') {
          throw new Error('需要管理员账号');
        }
        setUser(me);
        return refreshAll(token);
      })
      .catch((e) => {
        localStorage.removeItem(TOKEN_KEY);
        setToken(null);
        setUser(null);
        setError(e instanceof Error ? e.message : '登录失效');
      })
      .finally(() => setChecking(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  async function refreshAll(activeToken = token) {
    if (!activeToken) return;
    setError('');
    try {
      const [ext, slot, llm, agent, skill, member, run] = await Promise.all([
        request<ExtensionView[]>('/api/v1/extensions', activeToken),
        request<SlotView[]>('/api/v1/slots', activeToken),
        request<LlmProfileView[]>('/api/v1/llm-profiles', activeToken),
        request<AgentProfileView[]>('/api/v1/agent-profiles', activeToken),
        request<SkillView[]>('/api/v1/skills', activeToken),
        request<MemberView[]>('/api/v1/members', activeToken),
        request<RunAdminView[]>('/api/v1/admin/runs', activeToken),
      ]);
      setExtensions(ext);
      setSlots(slot);
      setLlmProfiles(llm);
      setAgents(agent);
      setSkills(skill);
      setMembers(member);
      setRuns(run);
    } catch (e) {
      setError(e instanceof Error ? e.message : '加载失败');
    }
  }

  async function handleLogin(event: FormEvent) {
    event.preventDefault();
    setError('');
    try {
      const result = await request<{ accessToken: string; user: User }>('/api/v1/auth/login', null, {
        method: 'POST',
        body: JSON.stringify({ username, password }),
      });
      if (result.user.role !== 'ADMIN') {
        throw new Error('该账号不是管理员');
      }
      localStorage.setItem(TOKEN_KEY, result.accessToken);
      setToken(result.accessToken);
      setUser(result.user);
      setPassword('');
      await refreshAll(result.accessToken);
    } catch (e) {
      setError(e instanceof Error ? e.message : '登录失败');
    }
  }

  async function toggleExtension(ext: ExtensionView) {
    if (!token) return;
    try {
      await request(`/api/v1/extensions/${ext.id}`, token, {
        method: 'PATCH',
        body: JSON.stringify({ enabled: !ext.enabled }),
      });
      await refreshAll();
    } catch (e) {
      setError(e instanceof Error ? e.message : '操作失败');
    }
  }

  async function installExtension(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file || !token) return;
    setError('');
    try {
      const form = new FormData();
      form.append('file', file);
      const response = await fetch('/api/v1/extensions/install', {
        method: 'POST',
        headers: { Authorization: `Bearer ${token}` },
        body: form,
      });
      if (!response.ok) {
        let message = `安装失败（HTTP ${response.status}）`;
        try {
          const body = await response.json();
          if (body?.error) message = body.error;
        } catch {
          // 忽略
        }
        throw new Error(message);
      }
      await refreshAll();
    } catch (e) {
      setError(e instanceof Error ? e.message : '安装失败');
    }
  }

  async function bindSlot(slot: SlotView, extensionId: string) {
    if (!token) return;
    try {
      const updated = await request<SlotView[]>(`/api/v1/slots/${slot.slot}/binding`, token, {
        method: 'PUT',
        body: JSON.stringify({ extensionId }),
      });
      setSlots(updated);
    } catch (e) {
      setError(e instanceof Error ? e.message : '绑定失败');
    }
  }

  async function createLlm(event: FormEvent) {
    event.preventDefault();
    if (!token) return;
    try {
      await request('/api/v1/llm-profiles', token, { method: 'POST', body: JSON.stringify(llmForm) });
      setLlmForm({ name: '', baseUrl: '', model: '', apiKey: '', isDefault: false });
      await refreshAll();
    } catch (e) {
      setError(e instanceof Error ? e.message : '创建失败');
    }
  }

  async function deleteLlm(id: number) {
    if (!token) return;
    try {
      await request(`/api/v1/llm-profiles/${id}`, token, { method: 'DELETE' });
      await refreshAll();
    } catch (e) {
      setError(e instanceof Error ? e.message : '删除失败');
    }
  }

  async function createAgent(event: FormEvent) {
    event.preventDefault();
    if (!token) return;
    try {
      await request('/api/v1/agent-profiles', token, { method: 'POST', body: JSON.stringify(agentForm) });
      setAgentForm({ name: '', systemPrompt: '', isDefault: false });
      await refreshAll();
    } catch (e) {
      setError(e instanceof Error ? e.message : '创建失败');
    }
  }

  async function deleteAgent(id: number) {
    if (!token) return;
    try {
      await request(`/api/v1/agent-profiles/${id}`, token, { method: 'DELETE' });
      await refreshAll();
    } catch (e) {
      setError(e instanceof Error ? e.message : '删除失败');
    }
  }

  async function createMember(event: FormEvent) {
    event.preventDefault();
    if (!token) return;
    try {
      await request('/api/v1/members', token, { method: 'POST', body: JSON.stringify(memberForm) });
      setMemberForm({ username: '', password: '', displayName: '', role: 'MEMBER' });
      await refreshAll();
    } catch (e) {
      setError(e instanceof Error ? e.message : '创建失败');
    }
  }

  async function deleteMember(id: number) {
    if (!token) return;
    try {
      await request(`/api/v1/members/${id}`, token, { method: 'DELETE' });
      await refreshAll();
    } catch (e) {
      setError(e instanceof Error ? e.message : '删除失败');
    }
  }

  function logout() {
    localStorage.removeItem(TOKEN_KEY);
    setToken(null);
    setUser(null);
  }

  if (checking) return <div className="center">加载中…</div>;

  if (!token || !user) {
    return (
      <div className="login-page">
        <form className="login-card" onSubmit={handleLogin}>
          <h1>Plugento 管理端</h1>
          <p className="hint">管理员登录</p>
          <label>
            用户名
            <input value={username} onChange={(e) => setUsername(e.target.value)} />
          </label>
          <label>
            密码
            <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} />
          </label>
          {error && <div className="error">{error}</div>}
          <button type="submit">登录</button>
        </form>
      </div>
    );
  }

  return (
    <div className="admin-shell">
      <header className="admin-header">
        <strong>Plugento 管理端</strong>
        <div className="header-right">
          <span className="hint">{user.displayName}（{user.role}）</span>
          <button className="secondary small" onClick={() => refreshAll()}>
            刷新
          </button>
          <button className="secondary small" onClick={logout}>
            退出
          </button>
        </div>
      </header>
      <nav className="tabs">
        {(
          [
            ['extensions', '扩展'],
            ['slots', '槽位绑定'],
            ['models', '模型'],
            ['assistants', '助手'],
            ['skills', '技能'],
            ['members', '成员'],
            ['runs', '运行记录'],
          ] as [Tab, string][]
        ).map(([key, label]) => (
          <button key={key} className={tab === key ? 'tab active' : 'tab'} onClick={() => setTab(key)}>
            {label}
          </button>
        ))}
      </nav>
      <main className="admin-content">
        {error && <div className="error">{error}</div>}

        {tab === 'extensions' && (
          <div className="stack">
            <div className="inline-form">
              <label className="upload-btn">
                安装插件 zip
                <input type="file" accept=".zip" hidden onChange={installExtension} />
              </label>
            </div>
            <table className="table">
              <thead>
                <tr>
                  <th>ID</th>
                  <th>名称</th>
                  <th>类型</th>
                  <th>版本</th>
                  <th>可信等级</th>
                  <th>状态</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                {extensions.map((ext) => (
                  <tr key={ext.id}>
                    <td className="mono">{ext.id}</td>
                    <td>{ext.name}</td>
                    <td>{ext.kind}</td>
                    <td>{ext.version}</td>
                    <td>{ext.trustLevel}</td>
                    <td>{ext.enabled ? '已启用' : '已停用'}</td>
                    <td>
                      <button className="secondary small" onClick={() => toggleExtension(ext)}>
                        {ext.enabled ? '停用' : '启用'}
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {tab === 'slots' && (
          <table className="table">
            <thead>
              <tr>
                <th>槽位</th>
                <th>当前绑定</th>
                <th>可选实现</th>
              </tr>
            </thead>
            <tbody>
              {slots.map((slot) => (
                <tr key={slot.slot}>
                  <td className="mono">{slot.slot}</td>
                  <td>{slot.currentExtensionId ?? '—'}</td>
                  <td className="inline-actions">
                    {slot.options.map((option) => (
                      <button
                        key={option.extensionId}
                        className={
                          option.extensionId === slot.currentExtensionId ? 'secondary small active' : 'secondary small'
                        }
                        onClick={() => bindSlot(slot, option.extensionId)}
                      >
                        {option.name}
                      </button>
                    ))}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}

        {tab === 'models' && (
          <div className="stack">
            <form className="inline-form" onSubmit={createLlm}>
              <input
                placeholder="名称"
                value={llmForm.name}
                onChange={(e) => setLlmForm({ ...llmForm, name: e.target.value })}
              />
              <input
                placeholder="Base URL（如 https://api.deepseek.com/v1）"
                value={llmForm.baseUrl}
                onChange={(e) => setLlmForm({ ...llmForm, baseUrl: e.target.value })}
              />
              <input
                placeholder="模型"
                value={llmForm.model}
                onChange={(e) => setLlmForm({ ...llmForm, model: e.target.value })}
              />
              <input
                type="password"
                placeholder="API Key（只写不回显）"
                value={llmForm.apiKey}
                onChange={(e) => setLlmForm({ ...llmForm, apiKey: e.target.value })}
              />
              <label className="check">
                <input
                  type="checkbox"
                  checked={llmForm.isDefault}
                  onChange={(e) => setLlmForm({ ...llmForm, isDefault: e.target.checked })}
                />
                设为默认
              </label>
              <button type="submit">新增模型</button>
            </form>
            <table className="table">
              <thead>
                <tr>
                  <th>名称</th>
                  <th>Base URL</th>
                  <th>模型</th>
                  <th>API Key</th>
                  <th>默认</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                {llmProfiles.map((llm) => (
                  <tr key={llm.id}>
                    <td>{llm.name}</td>
                    <td className="mono">{llm.baseUrl}</td>
                    <td>{llm.model}</td>
                    <td>{llm.hasApiKey ? '已配置' : '未配置'}</td>
                    <td>{llm.isDefault ? '是' : '否'}</td>
                    <td>
                      <button className="secondary small" onClick={() => deleteLlm(llm.id)}>
                        删除
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {tab === 'assistants' && (
          <div className="stack">
            <form className="inline-form" onSubmit={createAgent}>
              <input
                placeholder="助手名称"
                value={agentForm.name}
                onChange={(e) => setAgentForm({ ...agentForm, name: e.target.value })}
              />
              <input
                placeholder="系统提示词"
                value={agentForm.systemPrompt}
                onChange={(e) => setAgentForm({ ...agentForm, systemPrompt: e.target.value })}
              />
              <label className="check">
                <input
                  type="checkbox"
                  checked={agentForm.isDefault}
                  onChange={(e) => setAgentForm({ ...agentForm, isDefault: e.target.checked })}
                />
                设为默认
              </label>
              <button type="submit">新增助手</button>
            </form>
            <table className="table">
              <thead>
                <tr>
                  <th>名称</th>
                  <th>系统提示词</th>
                  <th>默认</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                {agents.map((agent) => (
                  <tr key={agent.id}>
                    <td>{agent.name}</td>
                    <td className="ellipsis">{agent.systemPrompt}</td>
                    <td>{agent.isDefault ? '是' : '否'}</td>
                    <td>
                      <button className="secondary small" onClick={() => deleteAgent(agent.id)}>
                        删除
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {tab === 'skills' && (
          <table className="table">
            <thead>
              <tr>
                <th>Key</th>
                <th>名称</th>
                <th>说明</th>
              </tr>
            </thead>
            <tbody>
              {skills.map((skill) => (
                <tr key={skill.key}>
                  <td className="mono">{skill.key}</td>
                  <td>{skill.name}</td>
                  <td>{skill.description}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}

        {tab === 'members' && (
          <div className="stack">
            <form className="inline-form" onSubmit={createMember}>
              <input
                placeholder="用户名"
                value={memberForm.username}
                onChange={(e) => setMemberForm({ ...memberForm, username: e.target.value })}
              />
              <input
                type="password"
                placeholder="初始密码（至少 8 位）"
                value={memberForm.password}
                onChange={(e) => setMemberForm({ ...memberForm, password: e.target.value })}
              />
              <input
                placeholder="显示名"
                value={memberForm.displayName}
                onChange={(e) => setMemberForm({ ...memberForm, displayName: e.target.value })}
              />
              <select
                value={memberForm.role}
                onChange={(e) => setMemberForm({ ...memberForm, role: e.target.value })}
              >
                <option value="MEMBER">MEMBER</option>
                <option value="ADMIN">ADMIN</option>
              </select>
              <button type="submit">新增成员</button>
            </form>
            <table className="table">
              <thead>
                <tr>
                  <th>ID</th>
                  <th>用户名</th>
                  <th>显示名</th>
                  <th>角色</th>
                  <th>操作</th>
                </tr>
              </thead>
              <tbody>
                {members.map((member) => (
                  <tr key={member.id}>
                    <td>{member.id}</td>
                    <td>{member.username}</td>
                    <td>{member.displayName}</td>
                    <td>{member.role}</td>
                    <td>
                      <button className="secondary small" onClick={() => deleteMember(member.id)}>
                        移除
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {tab === 'runs' && (
          <table className="table">
            <thead>
              <tr>
                <th>Run</th>
                <th>会话</th>
                <th>状态</th>
                <th>Prompt tokens</th>
                <th>Completion tokens</th>
                <th>开始时间</th>
                <th>错误</th>
              </tr>
            </thead>
            <tbody>
              {runs.map((run) => (
                <tr key={run.id}>
                  <td>{run.id}</td>
                  <td>{run.sessionId}</td>
                  <td>{run.status}</td>
                  <td>{run.promptTokens ?? '—'}</td>
                  <td>{run.completionTokens ?? '—'}</td>
                  <td className="mono">{run.startedAt ?? '—'}</td>
                  <td className="ellipsis">{run.errorMessage ?? ''}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </main>
    </div>
  );
}
