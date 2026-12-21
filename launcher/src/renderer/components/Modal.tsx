import { useEffect, type ReactNode } from 'react';
import { createPortal } from 'react-dom';
import { IconClose } from './Icons';

/** Модалка рисуется прямо в body: анимации страницы не сдвигают её, и она всегда по центру окна. */
export function Modal({ onClose, children, size = '' }: { onClose: () => void; children: ReactNode; size?: '' | 'sm' | 'wide' }) {
  useEffect(() => {
    const k = (e: KeyboardEvent) => e.key === 'Escape' && onClose();
    window.addEventListener('keydown', k);
    return () => window.removeEventListener('keydown', k);
  }, [onClose]);
  return createPortal(
    <div className="modal-root" role="dialog" aria-modal="true">
      <div className="modal-backdrop" onClick={onClose} />
      <div className={`modal glass${size ? ` modal--${size}` : ''}`}>
        <button className="icon-btn modal__close" aria-label="Закрыть" onClick={onClose}>
          <IconClose />
        </button>
        <div className="modal__scroll">{children}</div>
      </div>
    </div>,
    document.body,
  );
}
