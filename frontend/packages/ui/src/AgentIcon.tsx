import type { CSSProperties } from 'react';

/** Agent 图标：支持上传后的图片 URL（/api/v1/agent-icons/...）或 emoji 回退。 */
export function AgentIcon({
  icon,
  size = 36,
  className,
  style,
}: {
  icon?: string | null;
  size?: number;
  className?: string;
  style?: CSSProperties;
}) {
  const isImage = !!icon && (icon.startsWith('/') || icon.startsWith('http://') || icon.startsWith('https://'));
  return (
    <span
      className={`plugento-agent-icon${className ? ` ${className}` : ''}`}
      style={{ width: size, height: size, fontSize: Math.round(size * 0.5), ...style }}
    >
      {isImage ? <img src={icon} alt="" className="plugento-agent-icon-img" /> : <span>{icon || '🤖'}</span>}
    </span>
  );
}
