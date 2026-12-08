import { useEffect, type ReactNode } from 'react';
import { IconClose } from './Icons';

export function Modal({ onClose, children, size = '' }: { onClose: () => void; children: ReactNode; size?: '' | 'sm' | 'wide' }) {
  useEffect(() => {
    const k = (e: KeyboardEvent) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', k);
    return () => window.removeEventListener('keydown', k);
  }, [onClose]);
  return (
    <div className="modal-root" role="dialog" aria-modal="true">
      <div className="modal-backdrop" onClick={onClose} />
      <div className={`modal glass${size ? ` modal--${size}` : ''}`}>
        <button className="icon-btn modal__close" aria-label="Закрыть" onClick={onClose}>
          <IconClose />
        </button>
        {children}
      </div>
    </div>
  );
}
