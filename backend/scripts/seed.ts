/** Демо-данные для разработки: новости, промокод, changelog. Не трогает аккаунты. */
import { db } from '../src/db.js';

const now = Date.now();
const day = (n: number) => new Date(now + n * 86400000).toISOString();

if (!(db.prepare('SELECT COUNT(*) AS n FROM news').get() as { n: number }).n) {
  const ins = db.prepare('INSERT INTO news (kind, title, date, body) VALUES (?, ?, ?, ?)');
  ins.run('event', 'Зимний ивент: снежные бои и подарки под ёлкой', day(-1), '**Зимний ивент стартовал!** На спавне выросла ёлка, а под ней — подарки за ежедневные задания.');
  ins.run('update', 'Обновление 1.21.11 и новые арбузные грядки', day(-4), 'Сервер переехал на **Minecraft 1.21.11**. Лаунчер обновит клиент сам.');
  ins.run('news', 'Голосование за дату вайпа открыто', day(-7), 'Выберите в профиле лаунчера: вайп по плану или перенос на 1–3 недели.');
}
db.prepare('INSERT OR IGNORE INTO promo_codes (code, reward, max_uses) VALUES (?, ?, ?)').run('WINTER2026', 150, 1000);
db.prepare('INSERT OR IGNORE INTO launcher_changelog (version, date, changes) VALUES (?, ?, ?)').run(
  '1.0.0',
  new Date(now).toISOString().slice(0, 10),
  JSON.stringify(['Первый релиз Arbuzik Land Client', 'Проверка файлов по подписанному манифесту', 'Вход через аккаунт сайта']),
);
console.log('✔ демо-данные добавлены');
