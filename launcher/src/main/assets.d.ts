/** PNG вшиваются в main.js как data URL (loader в scripts/build-main.mjs). */
declare module '*.png' {
  const dataUrl: string;
  export default dataUrl;
}
