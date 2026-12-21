import os from 'node:os';

/** Как это устройство называется в списке сессий. */
export function deviceName(): string {
  const osName = process.platform === 'win32' ? 'Windows' : process.platform === 'darwin' ? 'macOS' : 'Linux';
  return `${osName} ${os.release().split('.')[0]} · Arbuzik Land Client`;
}
