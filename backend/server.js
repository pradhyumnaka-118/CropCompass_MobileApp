import 'dotenv/config';
import express from 'express';
import Database from 'better-sqlite3';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import { randomBytes } from 'node:crypto';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const port = Number(process.env.PORT || 8000);
const secretFile = path.join(here, '.jwt-secret');
const secret = process.env.JWT_SECRET || (existsSync(secretFile)
  ? readFileSync(secretFile, 'utf8').trim()
  : randomBytes(48).toString('hex'));
if (!process.env.JWT_SECRET && !existsSync(secretFile)) writeFileSync(secretFile, secret, { mode: 0o600 });
const dbPath = process.env.DATABASE_PATH || path.join(here, 'cropcompass.sqlite');
const db = new Database(dbPath);
db.pragma('journal_mode = WAL');
db.exec(`CREATE TABLE IF NOT EXISTS users (
  id TEXT PRIMARY KEY,
  email TEXT NOT NULL COLLATE NOCASE UNIQUE,
  password_hash TEXT NOT NULL,
  name TEXT NOT NULL DEFAULT '',
  district TEXT NOT NULL DEFAULT '',
  preferred_crop TEXT NOT NULL DEFAULT '',
  created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
)`);
if (!db.prepare("PRAGMA table_info(users)").all().some((column) => column.name === 'mandi')) {
  db.exec("ALTER TABLE users ADD COLUMN mandi TEXT NOT NULL DEFAULT ''");
}

const app = express();
app.disable('x-powered-by');
app.use(express.json({ limit: '16kb' }));
app.get('/health', (_req, res) => res.json({ status: 'ok' }));

const clean = (value, max = 120) => typeof value === 'string' ? value.trim().slice(0, max) : '';
const userView = (user) => ({
  id: user.id,
  email: user.email,
  name: user.name,
  district: user.district,
  preferredCrop: user.preferred_crop,
  mandi: user.mandi || '',
  createdAt: user.created_at,
});
const issueToken = (user) => jwt.sign({ sub: user.id }, secret, { expiresIn: '7d', issuer: 'cropcompass' });
const responseFor = (res, user, status = 200) => res.status(status).json({ accessToken: issueToken(user), user: userView(user) });

app.post('/v1/auth/signup', (req, res) => {
  const email = clean(req.body?.email, 254).toLowerCase();
  const password = typeof req.body?.password === 'string' ? req.body.password : '';
  const name = clean(req.body?.name);
  const district = clean(req.body?.district);
  const preferredCrop = clean(req.body?.preferredCrop);
  const mandi = clean(req.body?.mandi);
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return res.status(400).json({ error: 'Enter a valid email address.' });
  if (password.length < 8 || password.length > 128) return res.status(400).json({ error: 'Password must be 8 to 128 characters.' });
  if (!district || !preferredCrop) return res.status(400).json({ error: 'District and preferred crop are required.' });
  const id = randomBytes(16).toString('hex');
  try {
    db.prepare('INSERT INTO users (id,email,password_hash,name,district,preferred_crop,mandi) VALUES (?,?,?,?,?,?,?)')
      .run(id, email, bcrypt.hashSync(password, 12), name, district, preferredCrop, mandi);
  } catch (error) {
    if (error.code === 'SQLITE_CONSTRAINT_UNIQUE') return res.status(409).json({ error: 'An account with this email already exists.' });
    console.error('Could not create account:', error.message);
    return res.status(500).json({ error: 'Could not create account.' });
  }
  return responseFor(res, db.prepare('SELECT * FROM users WHERE id=?').get(id), 201);
});

app.post('/v1/auth/login', (req, res) => {
  const email = clean(req.body?.email, 254).toLowerCase();
  const password = typeof req.body?.password === 'string' ? req.body.password : '';
  const user = db.prepare('SELECT * FROM users WHERE email=?').get(email);
  if (!user || !bcrypt.compareSync(password, user.password_hash)) return res.status(401).json({ error: 'Email or password is incorrect.' });
  return responseFor(res, user);
});

function requireUser(req, res, next) {
  const token = req.get('authorization')?.match(/^Bearer\s+(.+)$/i)?.[1];
  if (!token) return res.status(401).json({ error: 'Please log in again.' });
  try {
    const claims = jwt.verify(token, secret, { issuer: 'cropcompass' });
    const user = db.prepare('SELECT * FROM users WHERE id=?').get(claims.sub);
    if (!user) return res.status(401).json({ error: 'Account not found.' });
    req.user = user;
    return next();
  } catch {
    return res.status(401).json({ error: 'Session expired. Please log in again.' });
  }
}

app.get('/v1/me', requireUser, (req, res) => res.json({ user: userView(req.user) }));
app.patch('/v1/me', requireUser, (req, res) => {
  const name = clean(req.body?.name);
  const district = clean(req.body?.district);
  const preferredCrop = clean(req.body?.preferredCrop);
  const mandi = clean(req.body?.mandi);
  if (!district || !preferredCrop) return res.status(400).json({ error: 'District and preferred crop are required.' });
  db.prepare('UPDATE users SET name=?,district=?,preferred_crop=?,mandi=?,updated_at=CURRENT_TIMESTAMP WHERE id=?')
    .run(name, district, preferredCrop, mandi, req.user.id);
  return res.json({ user: userView(db.prepare('SELECT * FROM users WHERE id=?').get(req.user.id)) });
});

app.use((error, _req, res, _next) => {
  if (error instanceof SyntaxError) return res.status(400).json({ error: 'Invalid JSON request.' });
  console.error('Request failed:', error.message);
  return res.status(500).json({ error: 'Server error.' });
});
app.listen(port, process.env.HOST || '127.0.0.1', () => console.log(`CropCompass account API listening on port ${port}; database: ${dbPath}`));
