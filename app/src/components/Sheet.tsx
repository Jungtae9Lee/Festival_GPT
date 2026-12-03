import { useRef, useState, type ReactNode } from 'react';

interface Props {
  onClose: () => void;
  children: ReactNode;
  actions?: ReactNode;
  label: string;
}

/** 바텀시트: 손잡이를 아래로 끌거나 바깥을 누르면 닫힌다. */
export function Sheet({ onClose, children, actions, label }: Props) {
  const [dy, setDy] = useState(0);
  const start = useRef<number | null>(null);

  const onDown = (e: React.PointerEvent) => {
    start.current = e.clientY;
    (e.target as HTMLElement).setPointerCapture(e.pointerId);
  };
  const onMove = (e: React.PointerEvent) => {
    if (start.current === null) return;
    setDy(Math.max(0, e.clientY - start.current));
  };
  const onUp = () => {
    if (start.current === null) return;
    start.current = null;
    if (dy > 90) onClose();
    else setDy(0);
  };

  return (
    <>
      <div className="dim-bg" onClick={onClose} />
      <div
        className="sheet"
        role="dialog"
        aria-modal="true"
        aria-label={label}
        style={dy ? { transform: `translateY(${dy}px)`, transition: 'none' } : { transition: 'transform 240ms cubic-bezier(.2,.8,.2,1)' }}
      >
        <div className="grab" onPointerDown={onDown} onPointerMove={onMove} onPointerUp={onUp} onPointerCancel={onUp}>
          <div className="handle" />
        </div>
        <div className="content">{children}</div>
        {actions && <div className="actions">{actions}</div>}
      </div>
    </>
  );
}
