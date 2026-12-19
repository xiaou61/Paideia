import type { ReactNode } from 'react';
import { Typography } from 'antd';

export type LoginFeature = {
  icon?: ReactNode;
  title: string;
  description: string;
};

export type LoginShellProps = {
  eyebrow: string;
  pill: string;
  heroTitle: ReactNode;
  heroDescription: string;
  features?: LoginFeature[];
  footnote?: string;
  title: string;
  subtitle: string;
  copyright?: string;
  children: ReactNode;
};

const FLOW_PATHS = [
  'M 18 34 C 110 34, 130 62, 220 62 S 320 88, 422 88',
  'M 18 62 C 110 62, 140 62, 220 62',
  'M 220 62 C 310 62, 330 34, 422 34',
];

/** 系统统一登录页外壳：白蓝分栏企业风，左侧品牌/能力介绍 + 右侧登录表单。 */
export function LoginShell({
  eyebrow,
  pill,
  heroTitle,
  heroDescription,
  features,
  footnote,
  title,
  subtitle,
  copyright,
  children,
}: LoginShellProps) {
  return (
    <div className="plugento-login-page">
      <div className="plugento-login-shell">
        <section className="plugento-login-hero">
          <div className="plugento-login-brand">
            <div className="plugento-login-brand-mark">P</div>
            <div>
              <div className="plugento-login-brand-kicker">{eyebrow}</div>
              <div className="plugento-login-brand-name">Plugento</div>
            </div>
          </div>

          <div className="plugento-login-hero-body">
            <div className="plugento-login-hero-pill">
              <span className="plugento-login-pill-dot" />
              {pill}
            </div>
            <h1>{heroTitle}</h1>
            <p>{heroDescription}</p>
          </div>

          {features && features.length > 0 && (
            <div className="plugento-login-features">
              {features.map((feature) => (
                <div className="plugento-login-feature" key={feature.title}>
                  <span className="plugento-login-feature-icon">{feature.icon}</span>
                  <div>
                    <div className="plugento-login-feature-title">{feature.title}</div>
                    <div className="plugento-login-feature-desc">{feature.description}</div>
                  </div>
                </div>
              ))}
            </div>
          )}

          <svg className="plugento-login-flow" viewBox="0 0 440 120" aria-hidden="true">
            {FLOW_PATHS.map((d, index) => (
              <path key={`base-${index}`} d={d} fill="none" stroke="rgba(255,255,255,0.16)" strokeWidth="1.4" />
            ))}
            {FLOW_PATHS.map((d, index) => (
              <g key={`flow-${index}`}>
                <path
                  d={d}
                  fill="none"
                  stroke="rgba(147,197,253,0.85)"
                  strokeWidth="1.8"
                  strokeDasharray="7 12"
                  className="plugento-login-flow-dash"
                  style={{ animationDelay: `${index * 0.35}s` }}
                />
                <circle r="3" fill="#bfdbfe">
                  <animateMotion dur={`${2.6 + index * 0.5}s`} repeatCount="indefinite" path={d} />
                </circle>
              </g>
            ))}
            <circle cx="18" cy="34" r="4.5" fill="#93c5fd" />
            <circle cx="18" cy="62" r="4.5" fill="#93c5fd" />
            <circle cx="220" cy="62" r="7" fill="#ffffff" fillOpacity="0.9" />
            <circle cx="220" cy="62" r="13" fill="none" stroke="rgba(255,255,255,0.32)" strokeWidth="1.2" />
            <circle cx="422" cy="34" r="4.5" fill="#86efac" />
            <circle cx="422" cy="88" r="4.5" fill="#86efac" />
          </svg>

          {footnote && <div className="plugento-login-footnote">{footnote}</div>}
        </section>

        <section className="plugento-login-panel">
          <div className="plugento-login-card">
            <div className="plugento-login-card-head">
              <div className="plugento-login-card-mark">P</div>
              <div>
                <Typography.Title level={4} style={{ margin: 0 }}>
                  {title}
                </Typography.Title>
                <Typography.Text type="secondary">{subtitle}</Typography.Text>
              </div>
            </div>
            {children}
          </div>
          {copyright && <div className="plugento-login-copyright">{copyright}</div>}
        </section>
      </div>
    </div>
  );
}
