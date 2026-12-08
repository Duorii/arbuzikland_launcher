import ReactMarkdown from 'react-markdown';

/** Markdown новостей. Сырой HTML не рендерится (react-markdown по умолчанию его экранирует). */
export function Markdown({ text }: { text: string }) {
  return (
    <div className="md">
      <ReactMarkdown
        skipHtml
        components={{
          a: ({ href, children }) => (
            <a
              href={href}
              onClick={(e) => {
                e.preventDefault();
                if (href) void window.arbuzik?.app.openExternal(href);
              }}
            >
              {children}
            </a>
          ),
          img: ({ src, alt }) => (typeof src === 'string' && src.startsWith('https://') ? <img src={src} alt={alt ?? ''} /> : null),
        }}
      >
        {text}
      </ReactMarkdown>
    </div>
  );
}
