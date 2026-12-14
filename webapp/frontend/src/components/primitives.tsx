import type { ReactNode } from 'react';
import { motion } from 'motion/react';
import { Icon } from './Icon';
import type { StatusKind } from '../lib/types';

export function StatusBadge({ kind, text }: { kind: StatusKind; text: string }) {
  const cls = kind === 'work' ? 'badge-work' : kind === 'warn' ? 'badge-warn' : 'badge-ok';
  return (
    <span className={`badge ${cls}`}>
      <span className="badge-dot" />
      <span>{text}</span>
    </span>
  );
}

export function PanelHead({
  icon,
  title,
  sub,
  children,
}: {
  icon: ReactNode;
  title: string;
  sub: string;
  children?: ReactNode;
}) {
  return (
    <div className="panel-head">
      <span className="panel-icon">
        <Icon>{icon}</Icon>
      </span>
      <div>
        <h2 className="panel-title">{title}</h2>
        <p className="panel-sub">{sub}</p>
      </div>
      {children}
    </div>
  );
}

export const MotionButton = motion.button;

/**
 * Generic segmented radio group (Liskov): the same component serves the
 * theme choice and the language choice with different options — callers
 * depend on this contract, not on screen-specific markup.
 */
export function SegmentedControl({
  label,
  options,
  value,
  onChange,
  layoutId,
  reduceMotion,
}: {
  label: string;
  options: readonly (readonly [string, string])[];
  value: string;
  onChange: (value: string) => void;
  layoutId: string;
  reduceMotion: boolean;
}) {
  return (
    <div className="segmented" role="radiogroup" aria-label={label}>
      {options.map(([optionValue, optionLabel]) => (
        <button
          key={optionValue}
          type="button"
          role="radio"
          aria-checked={value === optionValue}
          onClick={() => onChange(optionValue)}
        >
          {value === optionValue && (
            <motion.span
              className="segmented-pill"
              layoutId={layoutId}
              transition={
                reduceMotion
                  ? { duration: 0 }
                  : { type: 'spring', stiffness: 500, damping: 40 }
              }
            />
          )}
          {optionLabel}
        </button>
      ))}
    </div>
  );
}
