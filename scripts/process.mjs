import { once } from 'node:events';

export async function stopChild(child) {
  if (!child?.pid || child.exitCode !== null || child.signalCode !== null) return;
  // A child terminated by a signal keeps exitCode === null.
  const exited = once(child, 'exit');
  const force = setTimeout(() => {
    if (child.exitCode === null && child.signalCode === null) child.kill('SIGKILL');
  }, 1500);
  try {
    child.kill('SIGTERM');
    await exited;
  } finally { clearTimeout(force); }
}
