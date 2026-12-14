import { Tabs } from '@animate-ui/react/primitives/radix-ui';
import { Icon, I } from './Icon';
import type { Strings } from '../lib/strings';

export function Dock({ t }: { t: Strings }) {
  return (
    <Tabs.List className="dock" aria-label={t.navAria}>
      <Tabs.Trigger className="dock-item" value="overview">
        <Icon>{I.grid}</Icon>
        <span>{t.navOverview}</span>
      </Tabs.Trigger>
      <Tabs.Trigger className="dock-item" value="download">
        <Icon>{I.download}</Icon>
        <span>{t.navDownload}</span>
      </Tabs.Trigger>
      <Tabs.Trigger className="dock-item" value="log">
        <Icon>{I.terminal}</Icon>
        <span>{t.navLog}</span>
      </Tabs.Trigger>
      <Tabs.Trigger className="dock-item" value="settings">
        <Icon>{I.sliders}</Icon>
        <span>{t.navSettings}</span>
      </Tabs.Trigger>
    </Tabs.List>
  );
}
