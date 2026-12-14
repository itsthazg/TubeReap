import { useEffect, useState } from 'react';
import { fetchHealth } from '../api';

/**
 * Polls GET /api/health every 30s and returns the footer label
 * ("Server v<version>" or the offline text from the active language).
 * Extracted from App so the component only consumes the result.
 */
export function useServerHealth(offlineText: string): string {
  const [serverVersion, setServerVersion] = useState('');
  useEffect(() => {
    let alive = true;
    const poll = async () => {
      try {
        const h = await fetchHealth();
        if (alive) setServerVersion(`Server v${h.version}`);
      } catch {
        if (alive) setServerVersion(offlineText);
      }
    };
    void poll();
    const id = window.setInterval(poll, 30000);
    return () => {
      alive = false;
      window.clearInterval(id);
    };
  }, [offlineText]);
  return serverVersion;
}
