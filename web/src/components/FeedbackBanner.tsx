'use client';

import React, { useState } from 'react';

export interface FeedbackBannerProps {
  variant?: 'error' | 'warning' | 'success' | 'info';
  title?: string;
  message: string;
  code?: string;
  correlationId?: string;
  onRetry?: () => void;
  retryLabel?: string;
  onDismiss?: () => void;
}

export function FeedbackBanner({
  variant = 'error',
  title,
  message,
  code,
  correlationId,
  onRetry,
  retryLabel = 'Retry',
  onDismiss,
}: FeedbackBannerProps) {
  const [copied, setCopied] = useState(false);

  const handleCopy = async () => {
    if (!correlationId) return;
    try {
      await navigator.clipboard.writeText(correlationId);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1800);
    } catch {
      setCopied(false);
    }
  };

  const role = variant === 'error' || variant === 'warning' ? 'alert' : 'status';

  return (
    <div
      role={role}
      className={`feedback-banner feedback-banner--${variant}`}
      style={{
        display: 'flex',
        alignItems: 'flex-start',
        justifyContent: 'space-between',
        gap: '12px',
        padding: '12px 14px',
        borderRadius: '10px',
        border: '1px solid var(--border-strong, #fecaca)',
        background:
          variant === 'success'
            ? '#ecfdf5'
            : variant === 'warning'
              ? '#fffbeb'
              : variant === 'info'
                ? '#eff6ff'
                : '#fef2f2',
        color:
          variant === 'success'
            ? '#065f46'
            : variant === 'warning'
              ? '#92400e'
              : variant === 'info'
                ? '#1e40af'
                : '#991b1b',
      }}
    >
      <div style={{ minWidth: 0, flex: 1 }}>
        {(title || code) && (
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '4px', flexWrap: 'wrap' }}>
            {title && <strong style={{ fontSize: '0.92rem' }}>{title}</strong>}
            {code && (
              <code
                style={{
                  fontSize: '0.78rem',
                  padding: '2px 6px',
                  borderRadius: '6px',
                  background: 'rgba(15, 23, 42, 0.08)',
                }}
              >
                {code}
              </code>
            )}
          </div>
        )}
        <div style={{ fontSize: '0.9rem' }}>{message}</div>
        {correlationId && (
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginTop: '6px', flexWrap: 'wrap' }}>
            <span style={{ fontSize: '0.78rem', fontFamily: 'monospace', opacity: 0.9 }}>
              X-Correlation-Id: {correlationId}
            </span>
            <button
              type="button"
              className="btn"
              onClick={handleCopy}
              style={{ padding: '2px 8px', fontSize: '0.75rem' }}
            >
              {copied ? 'Copied' : 'Copy ID'}
            </button>
          </div>
        )}
      </div>

      <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexShrink: 0 }}>
        {onRetry && (
          <button type="button" className="btn" onClick={onRetry}>
            {retryLabel}
          </button>
        )}
        {onDismiss && (
          <button
            type="button"
            className="btn"
            onClick={onDismiss}
            aria-label="Dismiss message"
          >
            Dismiss
          </button>
        )}
      </div>
    </div>
  );
}