import { useEffect, useRef, useState, type ReactNode } from 'react';
import { AnimatePresence, motion, useReducedMotion } from 'motion/react';
import { Accordion, Switch, Tabs } from '@animate-ui/react/primitives/radix-ui';
import {
  downloadUrl,
  fetchHealth,
  fetchInfo,
  formatDuration,
  hostOf,
  probeDownload,
  validateUrl,
  type FormatDto,
  type InfoDto,
} from './api';

/* --------------------------------------------------------------- kieu & mac dinh */

type Screen = 'overview' | 'download' | 'log' | 'settings';
type ThemeChoice = 'system' | 'light' | 'dark';
type Lang = 'en' | 'vi';
type LogKind = 'info' | 'ok' | 'warn';
type StatusKind = 'ok' | 'work' | 'warn';

interface Settings {
  theme: ThemeChoice;
  language: Lang;
  boot: boolean;
  defaultFormat: string;
  autoScroll: boolean;
  clearBefore: boolean;
}

interface LogEntry {
  time: string;
  kind: LogKind;
  text: string;
}

type FmtRow = { key: string; label: string; spec: string };

const SETTINGS_KEY = 'tubereap-settings-v1';
const COUNTS_KEY = 'tubereap-counts-v1';
const DEFAULT_SETTINGS: Settings = {
  theme: 'system',
  language: 'en',
  boot: true,
  defaultFormat: 'best',
  autoScroll: true,
  clearBefore: false,
};
const TITLES: Record<Screen, string> = {
  overview: 'overviewTitle',
  download: 'downloadTitle',
  log: 'logTitle',
  settings: 'settingsTitle',
};
const KIND_LABEL: Record<LogKind, string> = { info: 'INFO', ok: 'OK', warn: 'WARN' };

const STR = {
  en: {
    bootCaption: 'Opening TubeReap…',
    skip: 'Skip to content',
    brandAria: 'TubeReap — back to Overview',
    themeGroup: 'Interface theme',
    lightAria: 'Light theme',
    darkAria: 'Dark theme',
    bannerForcing: 'is forcing dark mode on this page',
    bannerBody: 'so the Light theme is flipped to black. To see correct colors:',
    bannerSamsungMid: 'open a new tab to',
    bannerSamsungMid2: 'choose',
    bannerSamsungPost:
      'then relaunch the browser — or turn off Dark mode in Samsung Internet settings, or open this page in Chrome.',
    bannerCocPre: 'tap the',
    bannerCocMenu: 'menu ☰',
    bannerCocMid: 'of Cốc Cốc and turn off',
    bannerCocBold: 'Dark mode',
    bannerCocPost:
      '(or go to Settings → Interface and turn off Dark mode) — or open this page in Chrome.',
    bannerClose: 'Dismiss notification',
    navOverview: 'Overview',
    navDownload: 'Download',
    navLog: 'Log',
    navSettings: 'Settings',
    navAria: 'Main navigation',
    statusReady: 'Ready',
    statusWorking: 'Downloading',
    statusWarn: 'Needs attention',
    serverOffline: 'Server offline',
    ovTitle: 'Overview',
    ovDesc: 'Track downloads and activity from this session.',
    heroTitle: 'Download media',
    heroText: 'Save video and audio from direct links.',
    heroBtn: 'Start a download',
    apkBtn: 'Download APK',
    apkAria: 'Download the TubeReap Android APK',
    mSent: 'Files sent',
    mSentNote: 'Sent to the browser',
    mErrors: 'Failed downloads',
    mErrorsNote: 'Worth checking again',
    mLogs: 'Log entries',
    mLogsNote: 'This session',
    actTitle: 'Recent activity',
    actSub: 'The latest updates from this session.',
    viewLog: 'View log',
    logEmpty: 'No log entries yet.',
    dlTitle: 'Download',
    dlDesc: 'Paste a video or audio link, press Start, then pick a format to download.',
    setupTitle: 'Download setup',
    setupSub: 'Choose the source and file format.',
    urlLabel: 'Media link',
    urlPlaceholder: 'https://example',
    paste: 'Paste',
    startBtn: 'Start',
    converting: 'Converting…',
    termsPre: 'By using this service you agree to the ',
    termsLink: 'Terms of Use',
    termsPost: '.',
    termsTitle: 'Terms of Use',
    termsClose: 'Close',
    termsUpdated: 'Last updated: December 10, 2026',
    termsSections: [
      ['Acceptance of these terms', 'By using TubeReap you agree to these Terms of Use. If you do not agree, please do not use the service.'],
      ['Service description', 'TubeReap converts and downloads media from links you submit. Files are fetched by the server and streamed to your browser; they are not stored on the server after transfer.'],
      ['Acceptable use', 'Only download content you own or have the rights or permission to download. You are responsible for complying with copyright law and with the terms of any site you download from. Do not use the service for unlawful purposes.'],
      ['No warranties', 'The service is provided "as is", without warranties of any kind. Availability, speed and format quality depend on the source site and may change without notice.'],
      ['Limitation of liability', 'To the maximum extent permitted by law, TubeReap is not liable for any loss or damage arising from use of the service or from downloaded content.'],
      ['Privacy', 'Submitted links are processed by the server to retrieve the media you requested. Activity shown in the app is kept in your browser; operational server logs may record request metadata.'],
      ['Changes and contact', 'These terms may change; the current version is always the one shown here. Questions: open an issue on the project GitHub repository.'],
    ],
    noTitle: '(untitled)',
    fmtBlockText: 'Pick a row below to download it directly.',
    fmtGroupAria: 'Format groups',
    fmtEmptyVideo: 'No MP4 formats available.',
    fmtEmptyAudio: 'No MP3 formats available.',
    fmtEmptyOther: 'No other formats available.',
    fmtEmptyStart: 'Press “Start” to see the Video/Audio list for this link.',
    downloading: 'Downloading…',
    downloadingProcess: 'Download in progress…',
    downloadDone: 'Download complete!',
    notesTitle: 'Before you download',
    notesSub: 'Worth knowing first.',
    note1Title: 'Direct links',
    note1Text: 'Use a URL that points straight to a video or audio file, not a watch page.',
    note2Title: 'Format and save location',
    note2Text:
      'The server fetches the file and sends it to your browser without re-encoding. Your browser controls where it is saved.',
    howTitle: 'How to download with TubeReap',
    steps: [
      ['Paste the link', 'Paste a video or audio link into the box at the top of this page.'],
      ['Press Start', 'The link is analyzed and converted within a few seconds.'],
      ['Choose a format', 'Open the Audio or Video tab and press Download on the row you want.'],
    ],
    advTitle: 'Why TubeReap',
    adv: [
      ['Free, unlimited', 'Download as much as you want. No account or sign-up needed.'],
      ['Fast, in your browser', 'Links are analyzed and fetched fast, right in your browser.'],
      ['No account needed', 'No registration, no login, no extra software to install.'],
      ['Every available format', 'MP4, WebM, MP3, M4A… original quality preserved.'],
      ['Original quality', 'Files are fetched as-is from the source, with no recompression except the MP3 conversions you pick in the Audio tab.'],
      ['Every device', 'Phones, tablets and computers all work.'],
    ],
    faqTitle: 'Frequently asked questions',
    faqs: [
      [
        'What is TubeReap?',
        'TubeReap is a tool that downloads video and audio from direct links to your device, entirely in the browser and with nothing to install.',
      ],
      [
        'Is it free?',
        'Completely free and unlimited. No registration or sign-in is required.',
      ],
      [
        'Which formats are supported?',
        'Whatever formats the source offers — MP4 and WebM for video, MP3 and M4A for audio, at many quality/bitrate levels.',
      ],
      [
        'Can I download high quality?',
        'TubeReap keeps the source file untouched, so you get up to the highest quality the source provides, for example 720p or 1080p.',
      ],
      [
        'Does it work on phones?',
        'Yes. The interface adapts to phone screens and works in every modern browser.',
      ],
    ],
    privacyTitle: 'Privacy Policy',
    cookieTitle: 'Cookie Policy',
    cookieBannerText: 'We use one small functional cookie to remember your theme. No tracking, no ads.',
    cookieAccept: 'Accept',
    cookieLearn: 'Learn more',
    footerPrivacy: 'Privacy',
    footerCookies: 'Cookies',
    privacySections: [
      ['Data we process', 'When you submit a link, the server fetches it to retrieve the media you asked for. Downloads are streamed to your browser and are not stored on the server afterwards. Please do not submit links containing secrets or personal tokens.'],
      ['Storage in your browser', 'Your settings, theme choice and cookie consent are kept in your browser (localStorage and one functional cookie). Clearing your browser storage removes them.'],
      ['Server logs', 'While the server runs it may record request metadata (URLs, times, status codes) for operation and debugging. Operators should rotate and delete these logs regularly; deleting the log files removes this record.'],
      ['Your rights', 'You may request to know, access, rectify, erase, restrict or object to the processing of your data, or complain, via GitHub issues. Requests are answered within the timelines in Decree 356/2025 (Article 5): acknowledgement within 2 working days; access/rectification within 10 days; withdrawal of consent or restriction within 15 days; erasure within 20 days (extensions only where the rules allow). You can also delete your browser-side data at any time by clearing site data. This self-hosted instance is operated by you or your provider, who acts as the data controller.'],
      ['Security measures', 'Scheme allow-listing (http/https only), filename sanitization and download safeguards are applied. Deploy behind HTTPS (for example a tunnel or reverse proxy) for encrypted transport.'],
      ['Changes and contact', 'This policy may change; the current version is always the one shown here. Questions: open an issue on the project GitHub repository.'],
    ],
    cookieSections: [
      ['The one cookie we set', 'A functional cookie named tubereap-theme stores your light/dark choice so the page renders correctly on the next visit. It contains no identifier and is never used for tracking.'],
      ['What we do not use', 'No advertising, analytics or social-media tracking cookies are set by this site, and no data is sold or shared with third parties for marketing.'],
      ['Managing cookies', 'You can delete the cookie at any time in your browser settings. The site keeps working afterwards; your theme simply falls back to your system preference or saved settings.'],
    ],
    logTitle: 'Log',
    logDesc: 'View results and notifications from your downloads this session.',
    logPanelTitle: 'Activity log',
    logPanelSub: 'Download status and results.',
    logCollapseAria: 'Collapse or expand the log',
    logSession: 'This session',
    logClear: 'Clear log',
    logCleared: 'Log cleared.',
    openOriginal: 'Open original link',
    outTitle: 'Save location',
    outBrowser: 'Browser',
    outPath: 'Files are managed by your browser (Downloads folder)',
    copyAddrAria: 'Copy server address',
    copiedOk: 'Address copied.',
    copiedFail: 'Could not copy automatically.',
    logReady: 'TubeReap is ready.',
    logWaiting: 'Waiting for a media link.',
    setTitle: 'Settings',
    setDesc: 'Customize appearance, default format, and how the log behaves.',
    ifaceTitle: 'Interface',
    ifaceSub: 'Choose the theme and startup effect.',
    themeLabel: 'Theme',
    themeDesc: 'System mode follows your device appearance.',
    themeSystem: 'System',
    themeLight: 'Light',
    themeDark: 'Dark',
    langLabel: 'Language',
    langDesc: 'Display language for the whole interface.',
    bootLabel: 'Boot screen',
    bootDesc: 'Show the TubeReap logo for about a second when the app opens.',
    dlPanelSub: 'Defaults for each new download.',
    defFmtLabel: 'Default format',
    defFmtDesc: 'Preferred format when you start a download.',
    defFmtBest: 'Original file (default)',
    defFmtMp3: 'Audio MP3',
    apkPanelTitle: 'Android app',
    apkPanelSub: 'Install TubeReap on your phone.',
    apkVersion: 'TubeReap 0.0.1A (ALPHA)',
    apkDesc:
      'Signed APK served directly by this server. Android may ask you to allow installs from this browser.',
    footerApk: 'APK',
    logPanelSub2: 'Adjust how activity is recorded and shown.',
    autoScrollLabel: 'Auto-scroll to newest entry',
    autoScrollDesc: 'Keep the log scrolled to the end when new entries arrive.',
    clearBeforeLabel: 'Clear log before each download',
    clearBeforeDesc: 'Only keep the result of the most recent download.',
    savedNote: 'Settings are saved in this browser.',
    restoreBtn: 'Restore defaults',
    footerBeta: 'Beta build',
    footerRust: 'A Rust project',
    urlRequired: 'Enter a media link first.',
    urlInvalid: 'Enter a valid URL starting with https:// or http://.',
    msgClipboardFail: 'Could not read the clipboard. Paste directly into the link box.',
    msgClipboardEmpty: 'The clipboard has no text.',
    msgPasted: 'Link pasted from the clipboard.',
    msgConnectingPre: 'Connecting to ',
    msgFoundPre: 'Found ',
    msgFoundMid: ' formats for ',
    msgInfoFailPrefix: 'Could not analyze the link: ',
    msgSentOk: 'Sent the file to your browser to save.',
    msgDlFail: 'Could not download directly. Try opening the original link.',
    msgDefFmtChangedPre: 'Default format: ',
    msgResetDone: 'Default settings restored.',
  },
  vi: {
    bootCaption: 'Đang mở TubeReap…',
    skip: 'Chuyển tới nội dung',
    brandAria: 'TubeReap — về Tổng quan',
    themeGroup: 'Chủ đề giao diện',
    lightAria: 'Giao diện sáng',
    darkAria: 'Giao diện tối',
    bannerForcing: 'đang ép tối trang này',
    bannerBody: 'nên theme Sáng bị lật thành đen. Để xem đúng màu:',
    bannerSamsungMid: 'mở tab mới vào',
    bannerSamsungMid2: 'chọn',
    bannerSamsungPost:
      'rồi khởi động lại trình duyệt — hoặc tắt Dark mode trong Cài đặt Samsung Internet, hoặc mở trang bằng Chrome.',
    bannerCocPre: 'bấm',
    bannerCocMenu: 'menu ☰',
    bannerCocMid: 'của Cốc Cốc → tắt mục',
    bannerCocBold: 'Chế độ tối',
    bannerCocPost:
      '(hoặc vào Cài đặt → Giao diện → tắt Bật chế độ tối) — hoặc mở trang bằng Chrome.',
    bannerClose: 'Đóng thông báo',
    navOverview: 'Tổng quan',
    navDownload: 'Tải xuống',
    navLog: 'Nhật ký',
    navSettings: 'Cài đặt',
    navAria: 'Điều hướng chính',
    statusReady: 'Sẵn sàng',
    statusWorking: 'Đang tải',
    statusWarn: 'Cần kiểm tra',
    serverOffline: 'Server ngoại tuyến',
    ovTitle: 'Tổng quan',
    ovDesc: 'Theo dõi các lượt tải và hoạt động trong phiên này.',
    heroTitle: 'Tải xuống media',
    heroText: 'Lưu video và âm thanh từ liên kết trực tiếp.',
    heroBtn: 'Tạo lượt tải',
    apkBtn: 'Tải APK',
    apkAria: 'Tải APK Android của TubeReap',
    mSent: 'Tệp đã gửi',
    mSentNote: 'Chuyển đến trình duyệt',
    mErrors: 'Lượt tải lỗi',
    mErrorsNote: 'Cần kiểm tra lại',
    mLogs: 'Mục nhật ký',
    mLogsNote: 'Trong phiên hiện tại',
    actTitle: 'Hoạt động gần đây',
    actSub: 'Những cập nhật mới nhất trong phiên.',
    viewLog: 'Xem nhật ký',
    logEmpty: 'Chưa có mục nào trong nhật ký.',
    dlTitle: 'Tải xuống',
    dlDesc: 'Dán link video hoặc âm thanh, bấm Bắt đầu rồi chọn định dạng để tải.',
    setupTitle: 'Thiết lập tải xuống',
    setupSub: 'Chọn nguồn và định dạng tệp.',
    urlLabel: 'Liên kết media',
    urlPlaceholder: 'https://example',
    paste: 'Dán',
    startBtn: 'Bắt đầu',
    converting: 'Đang chuyển đổi…',
    termsPre: 'Khi dùng dịch vụ, bạn đồng ý với ',
    termsLink: 'Điều khoản sử dụng',
    termsPost: '.',
    termsTitle: 'Điều khoản sử dụng',
    termsClose: 'Đóng',
    termsUpdated: 'Cập nhật lần cuối: 10/12/2026',
    termsSections: [
      ['Chấp nhận điều khoản', 'Khi sử dụng TubeReap, bạn đồng ý với các Điều khoản sử dụng này. Nếu không đồng ý, vui lòng không sử dụng dịch vụ.'],
      ['Mô tả dịch vụ', 'TubeReap chuyển đổi và tải media từ các liên kết bạn gửi. Tệp được server lấy về và stream tới trình duyệt của bạn; tệp không được lưu trên server sau khi truyền xong.'],
      ['Sử dụng hợp lệ', 'Chỉ tải nội dung bạn sở hữu hoặc có quyền/hạn chế tải xuống hợp lệ. Bạn chịu trách nhiệm tuân thủ luật bản quyền và điều khoản của trang web bạn tải từ đó. Không dùng dịch vụ cho mục đích bất hợp pháp.'],
      ['Không bảo đảm', 'Dịch vụ được cung cấp "nguyên trạng", không kèm bất kỳ bảo đảm nào. Tình trạng hoạt động, tốc độ và chất lượng định dạng tùy thuộc vào trang nguồn và có thể thay đổi mà không cần báo trước.'],
      ['Giới hạn trách nhiệm', 'Trong phạm vi pháp luật cho phép, TubeReap không chịu trách nhiệm đối với bất kỳ tổn thất hay thiệt hại nào phát sinh từ việc sử dụng dịch vụ hoặc từ nội dung đã tải xuống.'],
      ['Quyền riêng tư', 'Các liên kết bạn gửi được server xử lý để lấy media bạn yêu cầu. Hoạt động hiển thị trong ứng dụng được lưu trên trình duyệt của bạn; nhật ký vận hành của server có thể ghi lại siêu dữ liệu của yêu cầu.'],
      ['Thay đổi và liên hệ', 'Các điều khoản này có thể thay đổi; phiên bản hiện hành luôn là phiên bản hiển thị ở đây. Thắc mắc: hãy mở issue trên kho GitHub của dự án.'],
    ],
    noTitle: '(không tiêu đề)',
    fmtBlockText: 'Chọn một dòng bên dưới để tải trực tiếp.',
    fmtGroupAria: 'Nhóm định dạng',
    fmtEmptyVideo: 'Không có định dạng MP4.',
    fmtEmptyAudio: 'Không có định dạng MP3.',
    fmtEmptyOther: 'Không có định dạng khác.',
    fmtEmptyStart: 'Nhấn “Bắt đầu” để xem danh sách Video/Audio của liên kết.',
    downloading: 'Đang tải…',
    downloadingProcess: 'Quá trình tải đang hoạt động…',
    downloadDone: 'Đã tải xong!',
    notesTitle: 'Lưu ý khi tải',
    notesSub: 'Trước khi bắt đầu.',
    note1Title: 'Liên kết trực tiếp',
    note1Text: 'Dùng URL trỏ tới tệp video hoặc âm thanh, không phải trang phát.',
    note2Title: 'Định dạng và vị trí lưu',
    note2Text:
      'Server tải tệp rồi gửi về trình duyệt, không chuyển mã. Vị trí lưu do trình duyệt quản lý.',
    howTitle: 'Cách tải xuống bằng TubeReap',
    steps: [
      ['Dán link', 'Dán link video hoặc âm thanh vào ô ở trên cùng trang này.'],
      ['Bấm Bắt đầu', 'Hệ thống phân tích liên kết và chuyển đổi trong vài giây.'],
      ['Chọn định dạng', 'Chọn mục Audio hoặc Video rồi bấm Download ở dòng muốn tải.'],
    ],
    advTitle: 'Ưu điểm của TubeReap',
    adv: [
      ['Miễn phí, không giới hạn', 'Tải bao nhiêu cũng được, không cần đăng ký hay đăng nhập.'],
      ['Nhanh, ngay trên trình duyệt', 'Phân tích và tải nhanh ngay trên trình duyệt của bạn.'],
      ['Không cần tài khoản', 'Không đăng ký, không đăng nhập, không cài thêm phần mềm.'],
      ['Mọi định dạng có sẵn', 'MP4, WebM, MP3, M4A… giữ nguyên chất lượng gốc của file.'],
      ['Giữ chất lượng gốc', 'Tệp được lấy nguyên bản từ nguồn, không nén lại, trừ các dòng MP3 chuyển đổi ở tab Audio.'],
      ['Mọi thiết bị', 'Điện thoại, máy tính bảng hay máy tính đều dùng được.'],
    ],
    faqTitle: 'Câu hỏi thường gặp',
    faqs: [
      [
        'TubeReap là gì?',
        'TubeReap là công cụ tải video và âm thanh từ liên kết trực tiếp về máy bạn, chạy hoàn toàn trên trình duyệt mà không cần cài phần mềm.',
      ],
      [
        'Dùng có miễn phí không?',
        'Hoàn toàn miễn phí và không giới hạn số lượt tải. Bạn cũng không cần đăng ký hay đăng nhập.',
      ],
      [
        'Hỗ trợ những định dạng nào?',
        'Các định dạng có sẵn trong bảng kết quả như MP4, WebM cho video và MP3, M4A cho âm thanh, kèm nhiều mức chất lượng/bitrate tùy theo nguồn.',
      ],
      [
        'Tải được chất lượng cao không?',
        'TubeReap giữ nguyên tệp gốc của nguồn nên tải được tới chất lượng cao nhất mà nguồn cung cấp, ví dụ 720p hay 1080p.',
      ],
      [
        'Dùng trên điện thoại được không?',
        'Được. Giao diện tự co theo màn hình điện thoại và hoạt động trên mọi trình duyệt hiện đại.',
      ],
    ],
    privacyTitle: 'Chính sách bảo mật',
    cookieTitle: 'Chính sách Cookie',
    cookieBannerText: 'Chúng tôi dùng một cookie chức năng nhỏ để nhớ theme của bạn. Không theo dõi, không quảng cáo.',
    cookieAccept: 'Chấp nhận',
    cookieLearn: 'Tìm hiểu thêm',
    footerPrivacy: 'Bảo mật',
    footerCookies: 'Cookie',
    privacySections: [
      ['Dữ liệu chúng tôi xử lý', 'Khi bạn gửi một liên kết, server sẽ tải liên kết đó để lấy media bạn yêu cầu. Tệp tải xuống được stream về trình duyệt và không được lưu trên server sau khi truyền xong. Vui lòng không gửi các liên kết chứa bí mật hoặc token cá nhân.'],
      ['Lưu trữ trên trình duyệt của bạn', 'Cài đặt, lựa chọn theme và chấp thuận cookie được lưu trên trình duyệt của bạn (localStorage và một cookie chức năng). Xoá dữ liệu trình duyệt sẽ xoá các mục này.'],
      ['Nhật ký máy chủ', 'Khi server đang chạy, nó có thể ghi lại siêu dữ liệu yêu cầu (URL, thời gian, mã trạng thái) để vận hành và gỡ lỗi. Người vận hành nên luân chuyển và xoá các nhật ký này định kỳ; xoá các tệp nhật ký sẽ xoá bản ghi này.'],
      ['Quyền của bạn', 'Bạn có thể yêu cầu được biết, truy cập, chỉnh sửa, xoá, hạn chế xử lý, phản đối xử lý hoặc khiếu nại qua GitHub issues. Yêu cầu được phản hồi theo thời hạn tại Điều 5 Nghị định 356/2025: xác nhận trong 2 ngày làm việc; truy cập/chỉnh sửa trong 10 ngày; rút đồng ý/hạn chế trong 15 ngày; xoá trong 20 ngày (gia hạn chỉ khi quy định cho phép). Bạn cũng có thể xoá dữ liệu phía trình duyệt bất cứ lúc nào bằng cách xoá dữ liệu trang. Phiên bản tự host này do bạn hoặc nhà cung cấp của bạn vận hành, với vai trò bên kiểm soát dữ liệu.'],
      ['Biện pháp bảo mật', 'Chỉ cho phép lược đồ http/https, làm sạch tên tệp và các biện pháp bảo vệ tải xuống được áp dụng. Hãy triển khai sau HTTPS (ví dụ tunnel hoặc reverse proxy) để truyền tải được mã hoá.'],
      ['Thay đổi và liên hệ', 'Chính sách này có thể thay đổi; phiên bản hiện hành luôn là phiên bản hiển thị ở đây. Thắc mắc: hãy mở issue trên kho GitHub của dự án.'],
    ],
    cookieSections: [
      ['Cookie duy nhất chúng tôi đặt', 'Một cookie chức năng tên tubereap-theme lưu lựa chọn sáng/tối của bạn để trang hiển thị đúng ở lần truy cập sau. Cookie không chứa mã định danh và không bao giờ dùng để theo dõi.'],
      ['Những gì chúng tôi không dùng', 'Trang này không đặt cookie quảng cáo, phân tích hay theo dõi mạng xã hội, và dữ liệu không được bán hoặc chia sẻ cho bên thứ ba vì mục đích tiếp thị.'],
      ['Quản lý cookie', 'Bạn có thể xoá cookie bất cứ lúc nào trong cài đặt trình duyệt. Trang vẫn hoạt động bình thường sau đó; theme chỉ đơn giản quay về theo hệ thống hoặc cài đặt đã lưu.'],
    ],
    logTitle: 'Nhật ký',
    logDesc: 'Xem kết quả và thông báo từ các lượt tải trong phiên.',
    logPanelTitle: 'Nhật ký hoạt động',
    logPanelSub: 'Trạng thái và kết quả tải.',
    logCollapseAria: 'Thu gọn hoặc mở rộng nhật ký',
    logSession: 'Phiên hiện tại',
    logClear: 'Xóa nhật ký',
    logCleared: 'Đã xoá nhật ký.',
    openOriginal: 'Mở liên kết gốc',
    outTitle: 'Vị trí lưu',
    outBrowser: 'Trình duyệt',
    outPath: 'Tệp do trình duyệt quản lý (thư mục Tải xuống)',
    copyAddrAria: 'Sao chép địa chỉ server',
    copiedOk: 'Đã sao chép đường dẫn.',
    copiedFail: 'Không thể sao chép tự động.',
    logReady: 'TubeReap đã sẵn sàng.',
    logWaiting: 'Đang chờ liên kết media.',
    setTitle: 'Cài đặt',
    setDesc: 'Tuỳ chỉnh giao diện, định dạng mặc định và cách nhật ký hoạt động.',
    ifaceTitle: 'Giao diện',
    ifaceSub: 'Chọn chủ đề và hiệu ứng khi mở ứng dụng.',
    themeLabel: 'Chủ đề',
    themeDesc: 'Chế độ hệ thống sẽ tự đổi theo thiết bị của bạn.',
    themeSystem: 'Hệ thống',
    themeLight: 'Sáng',
    themeDark: 'Tối',
    langLabel: 'Ngôn ngữ',
    langDesc: 'Ngôn ngữ hiển thị cho toàn bộ giao diện.',
    bootLabel: 'Màn hình khởi động',
    bootDesc: 'Hiện logo TubeReap trong khoảng một giây khi mở ứng dụng.',
    dlPanelSub: 'Giá trị mặc định cho mỗi lượt tải mới.',
    defFmtLabel: 'Định dạng mặc định',
    defFmtDesc: 'Định dạng ưu tiên khi bắt đầu tải.',
    defFmtBest: 'Tệp gốc (mặc định)',
    defFmtMp3: 'Âm thanh MP3',
    apkPanelTitle: 'Ứng dụng Android',
    apkPanelSub: 'Cài TubeReap trên điện thoại.',
    apkVersion: 'TubeReap 0.0.1A (ALPHA)',
    apkDesc:
      'APK đã ký, được phục vụ trực tiếp từ server này. Android có thể hỏi bạn cho phép cài đặt từ trình duyệt.',
    footerApk: 'APK',
    logPanelSub2: 'Điều chỉnh cách ghi và hiển thị hoạt động.',
    autoScrollLabel: 'Tự cuộn tới mục mới nhất',
    autoScrollDesc: 'Giữ khung nhật ký ở cuối khi có thông báo mới.',
    clearBeforeLabel: 'Xoá nhật ký trước mỗi lượt tải',
    clearBeforeDesc: 'Chỉ giữ lại kết quả của lượt tải gần nhất.',
    savedNote: 'Cài đặt được lưu trên trình duyệt này.',
    restoreBtn: 'Khôi phục mặc định',
    footerBeta: 'Bản thử nghiệm',
    footerRust: 'Dự án Rust',
    urlRequired: 'Hãy nhập liên kết media trước khi tải.',
    urlInvalid: 'Hãy nhập một URL hợp lệ bắt đầu bằng https:// hoặc http://.',
    msgClipboardFail: 'Không thể đọc bộ nhớ tạm. Hãy dán trực tiếp vào ô liên kết.',
    msgClipboardEmpty: 'Bộ nhớ tạm không có văn bản.',
    msgPasted: 'Đã dán liên kết từ bộ nhớ tạm.',
    msgConnectingPre: 'Đang kết nối tới ',
    msgFoundPre: 'Đã tìm thấy ',
    msgFoundMid: ' định dạng cho ',
    msgInfoFailPrefix: 'Không phân tích được liên kết: ',
    msgSentOk: 'Đã gửi tệp cho trình duyệt để lưu.',
    msgDlFail: 'Không thể tải trực tiếp. Hãy thử mở liên kết gốc.',
    msgDefFmtChangedPre: 'Định dạng mặc định: ',
    msgResetDone: 'Đã khôi phục cài đặt mặc định.',
  },
};
type Strings = (typeof STR)['en'];

function loadJson<T extends object>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(key);
    return raw ? { ...fallback, ...(JSON.parse(raw) as Partial<T>) } : { ...fallback };
  } catch {
    return { ...fallback };
  }
}

function saveJson(key: string, value: unknown): void {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    /* luu tru khong kha dung — bo qua */
  }
}

function nowTime(): string {
  const d = new Date();
  const p = (n: number) => String(n).padStart(2, '0');
  return `${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`;
}

/* --------------------------------------------------------------- bieu tuong (DESIGN.md §6) */

function Icon({ children }: { children: ReactNode }) {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true">
      {children}
    </svg>
  );
}

const I = {
  download: (
    <>
      <path d="M12 3v12m-4-4 4 4 4-4" />
      <path d="M4 16v3a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-3" />
    </>
  ),
  android: (
    <>
      <path d="M7 10a5 5 0 0 1 10 0v6H7z" />
      <path d="m8.5 7.5-1.5-2M15.5 7.5l1.5-2M10 13h.01M14 13h.01M9 19v1m6-1v1" />
    </>
  ),
  video: (
    <>
      <rect x="3" y="5" width="18" height="14" rx="3" />
      <path d="m10 9.5 5 2.5-5 2.5z" />
    </>
  ),
  audio: (
    <>
      <path d="M9 18V6l10-2v11" />
      <circle cx="6.5" cy="18" r="2.5" />
      <circle cx="15.5" cy="15" r="2.5" />
    </>
  ),
  plus: (
    <>
      <rect x="4" y="4" width="16" height="16" rx="3" />
      <path d="M12 8.5v7M8.5 12h7" />
    </>
  ),
  bolt: <path d="M13 2 4.5 13.5H11L9.5 22 19 10h-6.5z" />,
  shield: (
    <>
      <path d="M12 3l7 2.5V11c0 4.7-3 7.7-7 9-4-1.3-7-4.3-7-9V5.5z" />
      <path d="m9 11.5 2 2 4-4.5" />
    </>
  ),
  monitor: (
    <>
      <rect x="3" y="4" width="18" height="12" rx="2" />
      <path d="M9 20h6M12 16v4" />
    </>
  ),
  layers: (
    <>
      <path d="m12 3 9 5-9 5-9-5z" />
      <path d="m3 13 9 5 9-5" />
    </>
  ),
  user: (
    <>
      <circle cx="12" cy="8" r="3.5" />
      <path d="M5 20c1.5-3.4 4-5 7-5s5.5 1.6 7 5" />
    </>
  ),
  sliders: (
    <>
      <path d="M4 7h8m4 0h4M4 17h4m4 0h8" />
      <circle cx="14" cy="7" r="2" />
      <circle cx="10" cy="17" r="2" />
    </>
  ),
  link: (
    <>
      <path d="M10 13a4 4 0 0 0 5.7.3l3.1-3.1a4 4 0 0 0-5.7-5.7l-1.8 1.8" />
      <path d="M14 11a4 4 0 0 0-5.7-.3l-3.1 3.1a4 4 0 0 0 5.7 5.7l1.8-1.8" />
    </>
  ),
  clipboard: (
    <>
      <rect x="8" y="3" width="8" height="4" rx="1" />
      <path d="M16 5h3a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1h3" />
    </>
  ),
  hash: <path d="M10 4 8 20m8-16-2 16M4 9h16M3 15h16" />,
  list: <path d="M9 6h11M9 12h11M9 18h11M4 6h.01M4 12h.01M4 18h.01" />,
  search: (
    <>
      <circle cx="11" cy="11" r="7" />
      <path d="m20 20-3.8-3.8" />
    </>
  ),
  terminal: <path d="m4 6 6 6-6 6m8 0h8" />,
  chevron: <path d="m6 9 6 6 6-6" />,
  grid: (
    <>
      <rect x="3" y="3" width="7" height="7" rx="1.2" />
      <rect x="14" y="3" width="7" height="7" rx="1.2" />
      <rect x="3" y="14" width="7" height="7" rx="1.2" />
      <rect x="14" y="14" width="7" height="7" rx="1.2" />
    </>
  ),
  arrow: <path d="M4 12h15m-6-6 6 6-6 6" />,
  sun: (
    <>
      <circle cx="12" cy="12" r="4" />
      <path d="M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1.5 1.5m11 11L19 19M5 19l1.5-1.5m11-11L19 5" />
    </>
  ),
  moon: <path d="M20.8 15.4A9 9 0 0 1 8.6 3.2a9.1 9.1 0 1 0 12.2 12.2Z" />,
  alert: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M12 8v4m0 4h.01" />
    </>
  ),
  trash: <path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5m4-5v5" />,
  folder: <path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z" />,
  copy: (
    <>
      <rect x="8" y="8" width="12" height="12" rx="2" />
      <path d="M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2" />
    </>
  ),
  check: <path d="m5 12 4 4L19 6" />,
  info: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M12 11v5m0-8h.01" />
    </>
  ),
  external: <path d="M13 5h6v6m0-6-8 8m6 0v5a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1h5" />,
  code: <path d="m8 7-5 5 5 5m8-10 5 5-5 5m-3-13-2 16" />,
};

/* --------------------------------------------------------------- thanh phan nho */

function StatusBadge({ kind, text }: { kind: StatusKind; text: string }) {
  const cls = kind === 'work' ? 'badge-work' : kind === 'warn' ? 'badge-warn' : 'badge-ok';
  return (
    <span className={`badge ${cls}`}>
      <span className="badge-dot" />
      <span>{text}</span>
    </span>
  );
}

function PanelHead({
  icon,
  title,
  sub,
  children,
}: {
  icon: ReactNode;
  title: string;
  sub: string;
  children?: ReactNode;
}) {
  return (
    <div className="panel-head">
      <span className="panel-icon">
        <Icon>{icon}</Icon>
      </span>
      <div>
        <h2 className="panel-title">{title}</h2>
        <p className="panel-sub">{sub}</p>
      </div>
      {children}
    </div>
  );
}

/* Nhan cot File type kieu Y2Mate: "1080p (.mp4)" / "MP3 - 320kbps". */
function fileTypeLabel(f: FormatDto): string {
  if (f.audio_only) {
    return f.tbr ? `${f.ext.toUpperCase()} - ${Math.round(f.tbr)}kbps` : f.note || f.ext.toUpperCase();
  }
  if (f.height) return `${f.height}p (.${f.ext})`;
  if (f.resolution && f.resolution !== 'unknown') return `${f.resolution} (.${f.ext})`;
  return f.note ? `${f.note} (.${f.ext})` : `${f.ext.toUpperCase()} (.${f.ext})`;
}

const MotionButton = motion.button;

/* --------------------------------------------------------------- chu de */

type ResolvedTheme = 'light' | 'dark';

function systemTheme(): ResolvedTheme {
  try {
    return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  } catch {
    return 'dark';
  }
}

function resolveTheme(choice: ThemeChoice): ResolvedTheme {
  return choice === 'system' ? systemTheme() : choice;
}

/**
 * Ap theme thang len DOM + ghi cookie du phong. Goi ngay trong su kien bam
 * (khong cho React render xong) va du phong khi localStorage bi chan
 * (trinh duyet trong app/WebView hay che do rieng tu).
 */
function applyThemeToDom(resolved: ResolvedTheme): void {
  document.documentElement.dataset.theme = resolved;
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute('content', resolved === 'light' ? '#F2F2F4' : '#1D1D1D');
  // Bao cho trinh duyet biet trang dang o chu de nao de tat che do ep toi
  // (Samsung Internet/Chrome tu lap mau trang du nguoi dung da chon Sang).
  const scheme = document.querySelector('meta[name="color-scheme"]');
  if (scheme) scheme.setAttribute('content', resolved === 'light' ? 'only light' : 'dark');
  try {
    // Chi dat cookie sau khi nguoi dung da chap nhan banner (muc 01-C);
    // truoc do theme van dung tu localStorage/he thong.
    if (window.localStorage.getItem('tubereap-cookie-consent')) {
      document.cookie = `tubereap-theme=${resolved}; max-age=31536000; path=/; SameSite=Lax`;
    }
  } catch {
    /* cookie bi chan — localStorage van lo duoc */
  }
}

function cookieTheme(): ThemeChoice | null {
  try {
    const m = document.cookie.match(/(?:^|;\s*)tubereap-theme=(light|dark|system)/);
    return m ? (m[1] as ThemeChoice) : null;
  } catch {
    return null;
  }
}

function loadSettings(): Settings {
  const loaded = loadJson(SETTINGS_KEY, DEFAULT_SETTINGS);
  try {
    if (localStorage.getItem(SETTINGS_KEY) == null) {
      const fromCookie = cookieTheme();
      if (fromCookie) loaded.theme = fromCookie;
    }
  } catch {
    const fromCookie = cookieTheme();
    if (fromCookie) loaded.theme = fromCookie;
  }
  return loaded;
}

/* --------------------------------------------------------------- ung dung */

export default function App() {
  const reduceMotion = useReducedMotion() ?? false;
  const [screen, setScreen] = useState<Screen>('overview');
  const [settings, setSettings] = useState<Settings>(loadSettings);
  const t: Strings = STR[settings.language];
  const locale = settings.language === 'vi' ? 'vi-VN' : 'en-US';
  const [counts, setCounts] = useState(() => loadJson(COUNTS_KEY, { sent: 0, errors: 0 }));
  const [logEntries, setLogEntries] = useState<LogEntry[]>(() => [
    { time: nowTime(), kind: 'ok', text: STR[settings.language].logReady },
    { time: nowTime(), kind: 'info', text: STR[settings.language].logWaiting },
  ]);

  const [url, setUrl] = useState('');
  const [format, setFormat] = useState(settings.defaultFormat);
  const [urlError, setUrlError] = useState<string | null>(null);
  const [info, setInfo] = useState<InfoDto | null>(null);
  const [downloadingFormat, setDownloadingFormat] = useState<string | null>(null);
  const [justDone, setJustDone] = useState(false);
  const [legalOpen, setLegalOpen] = useState<null | 'terms' | 'privacy' | 'cookies'>(null);
  const [cookieConsent, setCookieConsent] = useState<boolean>(() => {
    try {
      return !!window.localStorage.getItem('tubereap-cookie-consent');
    } catch {
      return false;
    }
  });
  const [fmtTab, setFmtTab] = useState<'video' | 'audio' | 'other'>('video');
  const [busy, setBusy] = useState<'info' | 'download' | null>(null);
  const [progressText, setProgressText] = useState('');
  const [status, setStatus] = useState<{ kind: StatusKind; text: string }>({
    kind: 'ok',
    text: STR[settings.language].statusReady,
  });
  const [originalUrl, setOriginalUrl] = useState<string | null>(null);
  const [copyFeedback, setCopyFeedback] = useState('');
  const [serverVersion, setServerVersion] = useState('');
  const [bootVisible, setBootVisible] = useState(
    () => settings.boot && !window.matchMedia('(prefers-reduced-motion: reduce)').matches,
  );
  // Samsung Internet va Coc Coc mac dinh ep toi trang bang thuat toan rieng,
  // ke ca khi da khai bao color-scheme/prefers-color-scheme. Hien huong dan tat no.
  const [forcedDarkBrowser, setForcedDarkBrowser] = useState<'samsung' | 'coccoc' | null>(() => {
    const ua = navigator.userAgent;
    const browser = /SamsungBrowser/i.test(ua)
      ? 'samsung'
      : /CocBrowser|CocCoc/i.test(ua)
        ? 'coccoc'
        : null;
    if (!browser) return null;
    try {
      if (window.localStorage.getItem('tubereap-forcedark-banner-off') === browser) return null;
      if (browser === 'samsung' && window.localStorage.getItem('tubereap-samsung-banner-off')) {
        return null;
      }
    } catch {
      /* van hien banner */
    }
    return browser;
  });

  const logViewRef = useRef<HTMLDivElement | null>(null);

  /* ----- chu de ----- */
  const resolvedTheme = resolveTheme(settings.theme);

  useEffect(() => {
    applyThemeToDom(resolvedTheme);
  }, [resolvedTheme]);

  useEffect(() => {
    const mq = window.matchMedia('(prefers-color-scheme: dark)');
    const onChange = () => {
      if (settings.theme === 'system') applyThemeToDom(mq.matches ? 'dark' : 'light');
    };
    if (typeof mq.addEventListener === 'function') {
      mq.addEventListener('change', onChange);
      return () => mq.removeEventListener('change', onChange);
    }
    mq.addListener(onChange); // Safari/WebKit cu
    return () => mq.removeListener(onChange);
  }, [settings.theme]);

  useEffect(() => {
    document.documentElement.lang = settings.language;
  }, [settings.language]);

  const updateSettings = (patch: Partial<Settings>) => {
    setSettings((prev) => {
      const next = { ...prev, ...patch };
      saveJson(SETTINGS_KEY, next);
      return next;
    });
  };

  /** Chon theme: ap len DOM ngay trong su kien bam roi moi luu state. */
  const setThemeChoice = (choice: ThemeChoice) => {
    applyThemeToDom(resolveTheme(choice));
    updateSettings({ theme: choice });
  };

  /* ----- man hinh khoi dong ----- */
  useEffect(() => {
    if (!bootVisible) return;
    const t = window.setTimeout(() => setBootVisible(false), 1000);
    return () => window.clearTimeout(t);
  }, [bootVisible]);

  /* ----- chuyen man hinh: cuon len dau + focus tieu de ----- */
  useEffect(() => {
    window.scrollTo({ top: 0, behavior: reduceMotion ? 'auto' : 'smooth' });
    document.getElementById(TITLES[screen])?.focus({ preventScroll: true });
  }, [screen, reduceMotion]);

  /* ----- suc khoe server ----- */
  useEffect(() => {
    let alive = true;
    const poll = async () => {
      try {
        const h = await fetchHealth();
        if (alive) setServerVersion(`Server v${h.version}`);
      } catch {
        if (alive) setServerVersion(t.serverOffline);
      }
    };
    void poll();
    const id = window.setInterval(poll, 30000);
    return () => {
      alive = false;
      window.clearInterval(id);
    };
  }, []);

  /* ----- nhat ky ----- */
  const log = (kind: LogKind, text: string) => {
    setLogEntries((prev) => [...prev, { time: nowTime(), kind, text }]);
  };

  useEffect(() => {
    if (settings.autoScroll && logViewRef.current) {
      logViewRef.current.scrollTop = logViewRef.current.scrollHeight;
    }
  }, [logEntries, settings.autoScroll, screen]);

  const bumpCount = (key: 'sent' | 'errors') => {
    setCounts((prev) => {
      const next = { ...prev, [key]: prev[key] + 1 };
      saveJson(COUNTS_KEY, next);
      return next;
    });
  };

  /* ----- dan tu bo nho tam ----- */
  const pasteFromClipboard = async () => {
    if (!navigator.clipboard?.readText) {
      log('warn', t.msgClipboardFail);
      document.getElementById('urlInput')?.focus();
      return;
    }
    try {
      const text = await navigator.clipboard.readText();
      if (!text.trim()) {
        log('warn', t.msgClipboardEmpty);
        return;
      }
      setUrl(text.trim());
      setUrlError(null);
      log('info', t.msgPasted);
    } catch {
      log('warn', t.msgClipboardFail);
      document.getElementById('urlInput')?.focus();
    }
  };

  /* ----- lay thong tin ----- */
  const handleFetchInfo = async () => {
    if (busy) return;
    const trimmed = url.trim();
    const err = !trimmed ? t.urlRequired : validateUrl(trimmed) ? t.urlInvalid : null;
    setUrlError(err);
    if (err) {
      log('warn', err);
      return;
    }
    setJustDone(false);
    setBusy('info');
    setProgressText(t.converting);
    setStatus({ kind: 'work', text: t.statusWorking });
    log('info', `${t.msgConnectingPre}${hostOf(trimmed)}.`);
    try {
      const data = await fetchInfo(trimmed);
      setInfo(data);
      const selected =
        data.best ||
        (data.formats.length
          ? data.formats[data.formats.length - 1].format_id
          : settings.defaultFormat);
      setFormat(selected);
      setFmtTab(
        data.formats.some((f) => !f.audio_only && f.ext === 'mp4')
          ? 'video'
          : data.formats.some((f) => f.audio_only)
            ? 'audio'
            : 'other',
      );
      setOriginalUrl(null);
      setStatus({ kind: 'ok', text: t.statusReady });
      log('ok', `${t.msgFoundPre}${data.formats.length}${t.msgFoundMid}"${data.title || data.id}".`);
    } catch (e) {
      setStatus({ kind: 'warn', text: t.statusWarn });
      log('warn', `${t.msgInfoFailPrefix}${(e as Error).message}`);
      setOriginalUrl(trimmed);
    } finally {
      setBusy(null);
    }
  };

  useEffect(() => {
    if (!justDone) return;
    const id = window.setTimeout(() => setJustDone(false), 6000);
    return () => window.clearTimeout(id);
  }, [justDone]);

  useEffect(() => {
    if (!legalOpen) return;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setLegalOpen(null);
    };
    window.addEventListener('keydown', onKey);
    return () => {
      document.body.style.overflow = prevOverflow;
      window.removeEventListener('keydown', onKey);
    };
  }, [legalOpen]);

  /* ----- tai xuong ----- */
  const handleDownload = async (specOverride?: string) => {
    if (busy) return;
    const trimmed = url.trim();
    const err = !trimmed ? t.urlRequired : validateUrl(trimmed) ? t.urlInvalid : null;
    setUrlError(err);
    if (err) {
      log('warn', err);
      return;
    }
    const fmt = specOverride?.trim() || format.trim() || settings.defaultFormat || 'best';
    if (specOverride) setFormat(specOverride);
    setJustDone(false);
    if (settings.clearBefore) setLogEntries([]);
    setOriginalUrl(null);
    setDownloadingFormat(specOverride ?? null);
    setBusy('download');
    setProgressText(t.downloadingProcess);
    setStatus({ kind: 'work', text: t.statusWorking });
    log('info', `${t.msgConnectingPre}${hostOf(trimmed)}.`);
    try {
      await probeDownload(trimmed, fmt);
      const a = document.createElement('a');
      a.href = downloadUrl(trimmed, fmt);
      a.download = '';
      a.rel = 'noopener';
      document.body.appendChild(a);
      a.click();
      a.remove();
      bumpCount('sent');
      setStatus({ kind: 'ok', text: t.downloadDone });
      log('ok', t.msgSentOk);
      setProgressText(t.downloadDone);
      setJustDone(true);
    } catch (e) {
      bumpCount('errors');
      setStatus({ kind: 'warn', text: t.statusWarn });
      log('warn', t.msgDlFail);
      log('warn', (e as Error).message);
      setOriginalUrl(trimmed);
    } finally {
      setBusy(null);
      setDownloadingFormat(null);
    }
  };

  /* ----- sao chep dia chi server ----- */
  const copyOutput = async () => {
    const text = window.location.origin;
    let ok = false;
    try {
      await navigator.clipboard.writeText(text);
      ok = true;
    } catch {
      const area = document.createElement('textarea');
      area.value = text;
      area.setAttribute('readonly', '');
      area.style.position = 'fixed';
      area.style.opacity = '0';
      document.body.appendChild(area);
      area.select();
      try {
        ok = document.execCommand('copy');
      } catch {
        ok = false;
      }
      document.body.removeChild(area);
    }
    setCopyFeedback(ok ? t.copiedOk : t.copiedFail);
    window.setTimeout(() => setCopyFeedback(''), 2500);
  };

  const resetSettings = () => {
    applyThemeToDom(resolveTheme(DEFAULT_SETTINGS.theme));
    setSettings(DEFAULT_SETTINGS);
    saveJson(SETTINGS_KEY, DEFAULT_SETTINGS);
    setFormat(DEFAULT_SETTINGS.defaultFormat);
    log('info', t.msgResetDone);
  };

  const recent = [...logEntries].slice(-3).reverse();
  const metaItems = info
    ? [info.uploader, info.duration != null ? formatDuration(info.duration) : '', info.extractor].filter(
        Boolean,
      )
    : [];

  const allFormats = info?.formats ?? [];
  /* Phan loai kieu Y2Mate: Video chi MP4, Audio chi MP3 (chuyen ma khi can),
     Other gom cac dinh dang con lai (WebM, M4A...). */
  const videoRows: FmtRow[] = allFormats
    .filter((f) => !f.audio_only && f.ext === 'mp4')
    .slice()
    .sort((a, b) => (b.height ?? 0) - (a.height ?? 0) || (b.filesize ?? 0) - (a.filesize ?? 0))
    .map((f) => ({ key: f.format_id, label: fileTypeLabel(f), spec: f.format_id }));

  const audioRows: FmtRow[] = (() => {
    const audios = allFormats.filter((f) => f.audio_only);
    if (!audios.length) return [];
    const score = (f: FormatDto) =>
      (f.ext === 'mp3' ? 3 : f.ext === 'm4a' ? 2 : 1) * 1e12 +
      (f.tbr ?? 0) * 1e6 +
      (f.filesize ?? 0);
    const src = audios.slice().sort((x, y) => score(y) - score(x))[0];
    if (src.ext === 'mp3') {
      return [
        {
          key: src.format_id,
          label: src.tbr ? `MP3 - ${Math.round(src.tbr)}kbps` : 'MP3',
          spec: src.format_id,
        },
      ];
    }
    return [320, 256, 192, 128, 64].map((kbps) => ({
      key: `mp3-${kbps}`,
      label: `MP3 - ${kbps}kbps`,
      spec: `mp3:${src.format_id}:${kbps}`,
    }));
  })();

  const otherRows: FmtRow[] = allFormats
    .filter((f) => (f.audio_only ? f.ext !== 'mp3' : f.ext !== 'mp4'))
    .map((f) => ({ key: f.format_id, label: fileTypeLabel(f), spec: f.format_id }));

  /* Bang dinh dang kieu Y2Mate: File type | Format | Action (nut Download xanh). */
  const renderFmtTable = (rows: FmtRow[], emptyText: string) => {
    if (rows.length === 0) return <p className="fmt-empty">{emptyText}</p>;
    return (
      <div className="fmt-table-wrap">
        <table className="fmt-table">
          <colgroup>
            <col style={{ width: '44%' }} />
            <col style={{ width: '18%' }} />
            <col style={{ width: '38%' }} />
          </colgroup>
          <thead>
            <tr>
              <th>File type</th>
              <th>Format</th>
              <th>Action</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => {
              const busyThis = downloadingFormat === row.spec;
              return (
                <tr key={row.key}>
                  <td className="fmt-type">{row.label}</td>
                  <td className="fmt-auto">Auto</td>
                  <td>
                    <motion.button
                      type="button"
                      className="btn btn-download"
                      disabled={busy !== null}
                      whileTap={reduceMotion ? undefined : { scale: 0.98 }}
                      transition={{ duration: 0.12, ease: 'easeOut' }}
                      onClick={() => void handleDownload(row.spec)}
                    >
                      {busyThis ? (
                        <span className="spinner" aria-hidden="true" />
                      ) : (
                        <Icon>{I.download}</Icon>
                      )}
                      {busyThis ? t.downloading : 'Download'}
                    </motion.button>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    );
  };

  return (
    <>
      <AnimatePresence>
        {bootVisible && (
          <motion.div
            className="boot"
            role="status"
            aria-label={t.bootCaption}
            initial={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.3, ease: [0.3, 0, 1, 1] }}
            onClick={() => setBootVisible(false)}
          >
            <img className="boot-icon" src="/favicon.png" alt="" />
            <div className="boot-track" aria-hidden="true">
              <span className="boot-bar" />
            </div>
            <p className="boot-caption">{t.bootCaption}</p>
          </motion.div>
        )}
      </AnimatePresence>

      <a className="skip-link" href="#main">
        {t.skip}
      </a>

      <header className="topbar">
        <button
          type="button"
          className="brand"
          onClick={() => setScreen('overview')}
          aria-label={t.brandAria}
        >
          <span className="brand-mark">
            <img src="/favicon.png" alt="" />
          </span>
          <span className="brand-text">
            <strong>TubeReap</strong>
            <small>Media downloader</small>
          </span>
        </button>
        <div className="theme-pill" role="group" aria-label={t.themeGroup}>
          <button
            type="button"
            className="theme-btn"
            aria-label={t.lightAria}
            aria-pressed={resolvedTheme === 'light'}
            onClick={() => setThemeChoice('light')}
          >
            <Icon>{I.sun}</Icon>
          </button>
          <button
            type="button"
            className="theme-btn"
            aria-label={t.darkAria}
            aria-pressed={resolvedTheme === 'dark'}
            onClick={() => setThemeChoice('dark')}
          >
            <Icon>{I.moon}</Icon>
          </button>
        </div>
      </header>

      {forcedDarkBrowser && (
        <div className="samsung-banner-wrap">
          <div className="samsung-banner" role="note">
            <div>
              <strong>
                {forcedDarkBrowser === 'samsung' ? 'Samsung Internet' : 'Cốc Cốc'}{' '}
                {t.bannerForcing}
              </strong>{' '}
              {t.bannerBody}{' '}
              {forcedDarkBrowser === 'samsung' ? (
                <>
                  {t.bannerSamsungMid} <code>internet://flags#force-dark-behavior</code>{' '}
                  {t.bannerSamsungMid2} <b>Prefer Media Query Over Force Dark</b>{' '}
                  {t.bannerSamsungPost}
                </>
              ) : (
                <>
                  {t.bannerCocPre} <b>{t.bannerCocMenu}</b> {t.bannerCocMid} <b>{t.bannerCocBold}</b>{' '}
                  {t.bannerCocPost}
                </>
              )}
            </div>
            <button
              type="button"
              className="icon-square"
              aria-label={t.bannerClose}
              onClick={() => {
                setForcedDarkBrowser(null);
                try {
                  window.localStorage.setItem('tubereap-forcedark-banner-off', forcedDarkBrowser);
                } catch {
                  /* bo qua */
                }
              }}
            >
              <svg viewBox="0 0 24 24" aria-hidden="true">
                <path d="M6 6l12 12M18 6L6 18" />
              </svg>
            </button>
          </div>
        </div>
      )}

      <Tabs.Root value={screen} onValueChange={(v) => setScreen(v as Screen)}>
        <main id="main" className="page">
          {/* ================= Tong quan ================= */}
          <Tabs.Content value="overview" className="tab-panel">
            <div className="intro">
              <div>
                <h1 id="overviewTitle" tabIndex={-1}>
                  {t.ovTitle}
                </h1>
                <p className="desc">{t.ovDesc}</p>
              </div>
              <StatusBadge {...status} />
            </div>

            <div className="panel-hero">
              <div className="hero-copy">
                <h2>{t.heroTitle}</h2>
                <p>{t.heroText}</p>
                <div className="hero-actions">
                  <MotionButton
                    type="button"
                    className="btn btn-primary"
                    whileTap={reduceMotion ? undefined : { scale: 0.98 }}
                    onClick={() => setScreen('download')}
                  >
                    <Icon>{I.download}</Icon>
                    {t.heroBtn}
                  </MotionButton>
                  <a className="btn btn-secondary" href="/apk?v=4" download aria-label={t.apkAria}>
                    <Icon>{I.android}</Icon>
                    {t.apkBtn}
                  </a>
                </div>
              </div>
              <div className="hero-tile" aria-hidden="true">
                <span className="hero-grid-overlay" />
                <motion.img
                  src="/favicon.png"
                  alt=""
                  animate={reduceMotion ? undefined : { y: [0, -6, 0] }}
                  transition={{ duration: 4, repeat: Infinity, ease: 'easeInOut' }}
                />
              </div>
            </div>

            <div className="metrics">
              <div className="metric panel">
                <span className="metric-icon ok">
                  <Icon>{I.check}</Icon>
                </span>
                <span className="metric-value">{counts.sent.toLocaleString(locale)}</span>
                <span className="metric-label">{t.mSent}</span>
                <span className="metric-note">{t.mSentNote}</span>
              </div>
              <div className="metric panel">
                <span className="metric-icon warn">
                  <Icon>{I.alert}</Icon>
                </span>
                <span className="metric-value">{counts.errors.toLocaleString(locale)}</span>
                <span className="metric-label">{t.mErrors}</span>
                <span className="metric-note">{t.mErrorsNote}</span>
              </div>
              <div className="metric panel">
                <span className="metric-icon">
                  <Icon>{I.terminal}</Icon>
                </span>
                <span className="metric-value">{logEntries.length.toLocaleString(locale)}</span>
                <span className="metric-label">{t.mLogs}</span>
                <span className="metric-note">{t.mLogsNote}</span>
              </div>
            </div>

            <div className="panel">
              <div className="panel-head simple">
                <div>
                  <h2 className="panel-title">{t.actTitle}</h2>
                  <p className="panel-sub">{t.actSub}</p>
                </div>
                <button type="button" className="link-btn" onClick={() => setScreen('log')}>
                  {t.viewLog}
                  <Icon>{I.arrow}</Icon>
                </button>
              </div>
              <ul className="activity-list">
                {recent.length === 0 ? (
                  <li className="activity-empty">{t.logEmpty}</li>
                ) : (
                  recent.map((entry, idx) => (
                    <motion.li
                      key={`${entry.time}-${entry.text}-${idx}`}
                      className="activity-row"
                      initial={reduceMotion ? false : { opacity: 0, y: 4 }}
                      animate={{ opacity: 1, y: 0 }}
                      transition={{ duration: 0.2 }}
                    >
                      <span
                        className={`activity-icon${entry.kind === 'info' ? '' : ` kind-${entry.kind}`}`}
                      >
                        <Icon>{entry.kind === 'ok' ? I.check : entry.kind === 'warn' ? I.alert : I.info}</Icon>
                      </span>
                      <span className="activity-text">{entry.text}</span>
                      <span className="activity-time">{entry.time}</span>
                    </motion.li>
                  ))
                )}
              </ul>
            </div>
          </Tabs.Content>

          {/* ================= Tai xuong ================= */}
          <Tabs.Content value="download" className="tab-panel">
            <div className="intro">
              <div>
                <h1 id="downloadTitle" tabIndex={-1}>
                  {t.dlTitle}
                </h1>
                <p className="desc">{t.dlDesc}</p>
              </div>
            </div>

            <div className="stack">
              <div className="panel">
                <PanelHead icon={I.sliders} title={t.setupTitle} sub={t.setupSub} />
                <div className="fields">
                  <div className="field">
                    <label htmlFor="urlInput">{t.urlLabel}</label>
                    <div className="input-group input-group-lg">
                      <span className="input-icon">
                        <Icon>{I.link}</Icon>
                      </span>
                      <input
                        id="urlInput"
                        className="mono"
                        type="url"
                        inputMode="url"
                        autoComplete="off"
                        spellCheck={false}
                        placeholder={t.urlPlaceholder}
                        value={url}
                        aria-describedby={urlError ? 'urlError' : undefined}
                        onChange={(e) => {
                          setUrl(e.target.value);
                          if (urlError) setUrlError(null);
                        }}
                        onKeyDown={(e) => {
                          if (e.key === 'Enter') {
                            e.preventDefault();
                            void handleFetchInfo();
                          }
                        }}
                      />
                      <button
                        type="button"
                        className="paste-btn"
                        disabled={busy !== null}
                        onClick={() => void pasteFromClipboard()}
                      >
                        <Icon>{I.clipboard}</Icon>
                        {t.paste}
                      </button>
                    </div>
                    {urlError && (
                      <p className="field-error" id="urlError" role="alert">
                        {urlError}
                      </p>
                    )}
                  </div>

                  <div className="field">
                    <MotionButton
                      type="button"
                      className="btn btn-start"
                      disabled={busy !== null}
                      whileTap={reduceMotion ? undefined : { scale: 0.98 }}
                      onClick={() => void handleFetchInfo()}
                    >
                      {busy === 'info' ? (
                        <span className="spinner spinner-light" aria-hidden="true" />
                      ) : (
                        <Icon>{I.arrow}</Icon>
                      )}
                      {busy === 'info' ? t.converting : t.startBtn}
                    </MotionButton>
                    <p className="y2-terms">
                      {t.termsPre}<button type="button" className="y2-terms-link" onClick={() => setLegalOpen('terms')}>{t.termsLink}</button>{t.termsPost}
                    </p>
                  </div>

                  {info && (
                    <motion.div
                      className="meta-card"
                      initial={reduceMotion ? false : { opacity: 0, y: 6 }}
                      animate={{ opacity: 1, y: 0 }}
                      transition={{ duration: 0.25 }}
                    >
                      {info.thumbnail ? (
                        <img src={info.thumbnail} alt={info.title || ''} referrerPolicy="no-referrer" />
                      ) : null}
                      <div className="meta-text">
                        <h3>{info.title || t.noTitle}</h3>
                        <p className="meta-line">
                          {metaItems.map((part) => (
                            <span key={part}>{part}</span>
                          ))}
                        </p>
                        <p className="meta-extra">
                          {info.webpage_url ? hostOf(info.webpage_url) : ''}
                        </p>
                      </div>
                    </motion.div>
                  )}

                                    <AnimatePresence initial={false}>
                    {info && (
                      <motion.div
                        className="format-block"
                        key="format-block"
                        initial={reduceMotion ? { opacity: 0 } : { opacity: 0, y: 8 }}
                        animate={{ opacity: 1, y: 0 }}
                        exit={reduceMotion ? { opacity: 0 } : { opacity: 0, y: 6 }}
                        transition={{ duration: 0.25, ease: [0.22, 1, 0.36, 1] }}
                      >
                        <p className="format-block-text">
                          {t.fmtBlockText}
                        </p>
                        {info ? (
                          <div className="fmt-tabs">
                            <div className="fmt-tablist" role="tablist" aria-label={t.fmtGroupAria}>
                              <button
                                type="button"
                                role="tab"
                                aria-selected={fmtTab === 'audio'}
                                className="fmt-tab"
                                onClick={() => setFmtTab('audio')}
                              >
                                <Icon>{I.audio}</Icon>Audio
                              </button>
                              <button
                                type="button"
                                role="tab"
                                aria-selected={fmtTab === 'video'}
                                className="fmt-tab"
                                onClick={() => setFmtTab('video')}
                              >
                                <Icon>{I.video}</Icon>Video
                              </button>
                              <button
                                type="button"
                                role="tab"
                                aria-selected={fmtTab === 'other'}
                                className="fmt-tab"
                                onClick={() => setFmtTab('other')}
                              >
                                <Icon>{I.plus}</Icon>Other
                              </button>
                            </div>
                            {fmtTab === 'video' &&
                              renderFmtTable(videoRows, t.fmtEmptyVideo)}
                            {fmtTab === 'audio' &&
                              renderFmtTable(audioRows, t.fmtEmptyAudio)}
                            {fmtTab === 'other' && renderFmtTable(otherRows, t.fmtEmptyOther)}
                          </div>
                        ) : (
                          <p className="fmt-empty">
                            {t.fmtEmptyStart}
                          </p>
                        )}
                      </motion.div>
                    )}
                  </AnimatePresence>

                  <AnimatePresence>
                    {(busy || justDone) && (
                      <motion.div
                        className="progress-wrap"
                        aria-busy={busy !== null}
                        key="progress"
                        initial={{ opacity: 0 }}
                        animate={{ opacity: 1 }}
                        exit={{ opacity: 0 }}
                      >
                        <div
                          className="progress-track"
                          role="progressbar"
                          aria-valuemin={0}
                          aria-valuemax={100}
                          aria-valuenow={justDone && !busy ? 100 : 50}
                        >
                          <span className={justDone && !busy ? 'progress-bar done' : 'progress-bar'} />
                        </div>
                        <p className={justDone && !busy ? 'progress-text done' : 'progress-text'}>
                          {progressText}
                        </p>
                      </motion.div>
                    )}
                  </AnimatePresence>
                </div>

              </div>

              <div className="panel">
                <PanelHead icon={I.info} title={t.notesTitle} sub={t.notesSub} />
                <div className="notes">
                  <div className="note">
                    <h3>{t.note1Title}</h3>
                    <p>{t.note1Text}</p>
                  </div>
                  <div className="note">
                    <h3>{t.note2Title}</h3>
                    <p>
                      {t.note2Text}
                    </p>
                  </div>
                </div>
                <div className="panel-foot">
                  <StatusBadge {...status} />
                  <button type="button" className="link-btn" onClick={() => setScreen('log')}>
                    {t.viewLog}
                  </button>
                </div>
              </div>

              <section className="y2-section" aria-labelledby="y2HowTitle">
                <h2 className="y2-h2" id="y2HowTitle">
                  {t.howTitle}
                </h2>
                <div className="y2-steps">
                  {t.steps.map(([title, desc], i) => (
                    <div className="panel y2-step" key={title}>
                      <span className="y2-step-num">{i + 1}</span>
                      <h3>{title}</h3>
                      <p>{desc}</p>
                    </div>
                  ))}
                </div>
              </section>

              <section className="y2-section" aria-labelledby="y2AdvTitle">
                <h2 className="y2-h2" id="y2AdvTitle">
                  {t.advTitle}
                </h2>
                <div className="y2-adv-grid">
                  {[I.check, I.bolt, I.user, I.layers, I.download, I.monitor].map((icon, i) => {
                      const [title, desc] = t.adv[i];
                      return (
                    <div className="panel y2-adv" key={title}>
                      <span className="panel-icon">
                        <Icon>{icon}</Icon>
                      </span>
                      <h3>{title}</h3>
                      <p>{desc}</p>
                    </div>
                      );
                    })}
                </div>
              </section>

              <section className="y2-section" aria-labelledby="y2FaqTitle">
                <h2 className="y2-h2" id="y2FaqTitle">
                  {t.faqTitle}
                </h2>
                <Accordion.Root type="single" collapsible className="faq-list">
                  {t.faqs.map(([q, a], i) => (
                    <Accordion.Item value={`q${i}`} className="faq-item" key={q}>
                      <Accordion.Header asChild>
                        <h3>
                          <Accordion.Trigger className="faq-q">
                            <span>{q}</span>
                            <Icon>{I.chevron}</Icon>
                          </Accordion.Trigger>
                        </h3>
                      </Accordion.Header>
                      <Accordion.Content className="faq-a">
                        <div className="faq-a-inner">{a}</div>
                      </Accordion.Content>
                    </Accordion.Item>
                  ))}
                </Accordion.Root>
              </section>
            </div>
          </Tabs.Content>

          {/* ================= Nhat ky ================= */}
          <Tabs.Content value="log" className="tab-panel">
            <div className="intro">
              <div>
                <h1 id="logTitle" tabIndex={-1}>
                  {t.logTitle}
                </h1>
                <p className="desc">{t.logDesc}</p>
              </div>
            </div>

            <div className="panel">
              <Accordion.Root type="single" collapsible defaultValue="log">
                <Accordion.Item value="log">
                  <Accordion.Header asChild>
                    <div className="panel-head no-border">
                      <span className="panel-icon">
                        <Icon>{I.terminal}</Icon>
                      </span>
                      <div>
                        <h2 className="panel-title">{t.logPanelTitle}</h2>
                        <p className="panel-sub">{t.logPanelSub}</p>
                      </div>
                      <span style={{ marginLeft: 'auto' }}>
                        <StatusBadge {...status} />
                      </span>
                      <Accordion.Trigger
                        className="icon-square"
                        aria-label={t.logCollapseAria}
                      >
                        <Icon>{I.chevron}</Icon>
                      </Accordion.Trigger>
                    </div>
                  </Accordion.Header>
                  <Accordion.Content className="log-accordion-content">
                    <div id="logBody">
                      <div className="log-toolbar">
                        <span className="log-session-label">{t.logSession}</span>
                        <button
                          type="button"
                          className="ghost-btn"
                          disabled={logEntries.length === 0}
                          onClick={() => {
                            setLogEntries([]);
                            log('info', t.logCleared);
                          }}
                        >
                          <Icon>{I.trash}</Icon>
                          {t.logClear}
                        </button>
                      </div>
                      <div
                        className="log-view"
                        ref={logViewRef}
                        role="log"
                        aria-live="polite"
                        aria-label={t.logPanelTitle}
                      >
                        {logEntries.length === 0 ? (
                          <p className="log-empty">{t.logEmpty}</p>
                        ) : (
                          logEntries.map((entry, idx) => (
                            <div className="log-line" key={`${entry.time}-${idx}`}>
                              <span className="log-time">{entry.time}</span>
                              <span className={`log-kind kind-${entry.kind}`}>
                                {KIND_LABEL[entry.kind]}
                              </span>
                              <span className="log-text">{entry.text}</span>
                            </div>
                          ))
                        )}
                      </div>
                      {originalUrl && (
                        <p className="open-original">
                          <a href={originalUrl} target="_blank" rel="noopener noreferrer">
                            {t.openOriginal}
                            <Icon>{I.external}</Icon>
                          </a>
                        </p>
                      )}
                    </div>
                  </Accordion.Content>
                </Accordion.Item>
              </Accordion.Root>

              <div className="panel-foot output-foot">
                <span className="output-icon">
                  <Icon>{I.folder}</Icon>
                </span>
                <div className="output-text">
                  <span className="output-title">
                    {t.outTitle} <span className="muted">· {t.outBrowser}</span>
                  </span>
                  <span className="output-path mono">
                    {t.outPath}
                  </span>
                </div>
                <button
                  type="button"
                  className="icon-square"
                  aria-label={t.copyAddrAria}
                  onClick={() => void copyOutput()}
                >
                  <Icon>{I.copy}</Icon>
                </button>
                {copyFeedback && (
                  <span className="copy-feedback" role="status">
                    {copyFeedback}
                  </span>
                )}
              </div>
            </div>
          </Tabs.Content>

          {/* ================= Cai dat ================= */}
          <Tabs.Content value="settings" className="tab-panel">
            <div className="intro">
              <div>
                <h1 id="settingsTitle" tabIndex={-1}>
                  {t.setTitle}
                </h1>
                <p className="desc">
                  {t.setDesc}
                </p>
              </div>
            </div>

            <div className="stack">
              <div className="panel">
                <PanelHead
                  icon={resolvedTheme === 'dark' ? I.moon : I.sun}
                  title={t.ifaceTitle}
                  sub={t.ifaceSub}
                />
                <div className="setting-row">
                  <div>
                    <h3>{t.themeLabel}</h3>
                    <p>{t.themeDesc}</p>
                  </div>
                  <div className="segmented" role="radiogroup" aria-label={t.themeLabel}>
                    {(
                      [
                        ['system', t.themeSystem],
                        ['light', t.themeLight],
                        ['dark', t.themeDark],
                      ] as [ThemeChoice, string][]
                    ).map(([value, label]) => (
                      <button
                        key={value}
                        type="button"
                        role="radio"
                        aria-checked={settings.theme === value}
                        onClick={() => setThemeChoice(value)}
                      >
                        {settings.theme === value && (
                          <motion.span
                            className="segmented-pill"
                            layoutId="theme-seg-pill"
                            transition={
                              reduceMotion
                                ? { duration: 0 }
                                : { type: 'spring', stiffness: 500, damping: 40 }
                            }
                          />
                        )}
                        {label}
                      </button>
                    ))}
                  </div>
                </div>
                                <div className="setting-row">
                  <div>
                    <h3>{t.langLabel}</h3>
                    <p>{t.langDesc}</p>
                  </div>
                  <div className="segmented" role="radiogroup" aria-label={t.langLabel}>
                    {(
                      [
                        ['en', 'English'],
                        ['vi', 'Tiếng Việt'],
                      ] as [Lang, string][]
                    ).map(([value, label]) => (
                      <button
                        key={value}
                        type="button"
                        role="radio"
                        aria-checked={settings.language === value}
                        onClick={() => updateSettings({ language: value })}
                      >
                        {settings.language === value && (
                          <motion.span
                            className="segmented-pill"
                            layoutId="lang-seg-pill"
                            transition={
                              reduceMotion
                                ? { duration: 0 }
                                : { type: 'spring', stiffness: 500, damping: 40 }
                            }
                          />
                        )}
                        {label}
                      </button>
                    ))}
                  </div>
                </div>
<div className="setting-row">
                  <div>
                    <h3>{t.bootLabel}</h3>
                    <p>{t.bootDesc}</p>
                  </div>
                  <Switch.Root
                    className="switch"
                    aria-label={t.bootLabel}
                    checked={settings.boot}
                    onCheckedChange={(v) => updateSettings({ boot: v })}
                  >
                    <Switch.Thumb className="switch-knob" />
                  </Switch.Root>
                </div>
              </div>

              <div className="panel">
                <PanelHead
                  icon={I.android}
                  title={t.apkPanelTitle}
                  sub={t.apkPanelSub}
                />
                <div className="setting-row">
                  <div>
                    <h3>{t.apkVersion}</h3>
                    <p>{t.apkDesc}</p>
                  </div>
                  <a className="btn btn-primary" href="/apk?v=4" download aria-label={t.apkAria}>
                    <Icon>{I.android}</Icon>
                    {t.apkBtn}
                  </a>
                </div>
              </div>

              <div className="panel">
                <PanelHead
                  icon={I.download}
                  title={t.navDownload}
                  sub={t.dlPanelSub}
                />
                <div className="setting-row">
                  <div>
                    <h3>{t.defFmtLabel}</h3>
                    <p>{t.defFmtDesc}</p>
                  </div>
                  <select
                    className="select"
                    aria-label={t.defFmtLabel}
                    value={settings.defaultFormat}
                    onChange={(e) => {
                      updateSettings({ defaultFormat: e.target.value });
                      setFormat(e.target.value);
                      log('info', `${t.msgDefFmtChangedPre}${e.target.value}.`);
                    }}
                  >
                    <option value="best">best: {t.defFmtBest}</option>
                    <option value="mp4">mp4: Video MP4</option>
                    <option value="webm">webm: Video WebM</option>
                    <option value="mp3">mp3: {t.defFmtMp3}</option>
                  </select>
                </div>
              </div>

              <div className="panel">
                <PanelHead
                  icon={I.terminal}
                  title={t.navLog}
                  sub={t.logPanelSub2}
                />
                <div className="setting-row">
                  <div>
                    <h3>{t.autoScrollLabel}</h3>
                    <p>{t.autoScrollDesc}</p>
                  </div>
                  <Switch.Root
                    className="switch"
                    aria-label={t.autoScrollLabel}
                    checked={settings.autoScroll}
                    onCheckedChange={(v) => updateSettings({ autoScroll: v })}
                  >
                    <Switch.Thumb className="switch-knob" />
                  </Switch.Root>
                </div>
                <div className="setting-row">
                  <div>
                    <h3>{t.clearBeforeLabel}</h3>
                    <p>{t.clearBeforeDesc}</p>
                  </div>
                  <Switch.Root
                    className="switch"
                    aria-label={t.clearBeforeLabel}
                    checked={settings.clearBefore}
                    onCheckedChange={(v) => updateSettings({ clearBefore: v })}
                  >
                    <Switch.Thumb className="switch-knob" />
                  </Switch.Root>
                </div>
                <div className="panel-foot">
                  <span className="muted small">{t.savedNote}</span>
                  <button type="button" className="btn btn-secondary" onClick={resetSettings}>
                    {t.restoreBtn}
                  </button>
                </div>
              </div>
            </div>
          </Tabs.Content>

          <footer className="app-footer">
            <span>
              <strong>TubeReap</strong>
            </span>
            <span className="footer-right">
              <Icon>{I.code}</Icon>
              {t.footerRust}
              <a className="footer-terms" href="/apk?v=4" download>
                {t.footerApk}
              </a>
              <button type="button" className="footer-terms" onClick={() => setLegalOpen('terms')}>
                {t.termsLink}
              </button>
              <button type="button" className="footer-terms" onClick={() => setLegalOpen('privacy')}>
                {t.footerPrivacy}
              </button>
              <button type="button" className="footer-terms" onClick={() => setLegalOpen('cookies')}>
                {t.footerCookies}
              </button>
              {serverVersion && <span className="muted">{serverVersion}</span>}
            </span>
          </footer>
        </main>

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
      </Tabs.Root>

      <AnimatePresence>
        {!cookieConsent && (
          <motion.div
            className="cookie-banner"
            role="region"
            aria-label={t.cookieTitle}
            initial={reduceMotion ? { opacity: 0 } : { opacity: 0, y: 16 }}
            animate={{ opacity: 1, y: 0 }}
            exit={reduceMotion ? { opacity: 0 } : { opacity: 0, y: 12 }}
            transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}
          >
            <p>{t.cookieBannerText}</p>
            <div className="cookie-banner-actions">
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setLegalOpen('cookies')}
              >
                {t.cookieLearn}
              </button>
              <button
                type="button"
                className="btn btn-download btn-sm"
                onClick={() => {
                  try {
                    window.localStorage.setItem('tubereap-cookie-consent', '1');
                    document.cookie = `tubereap-theme=${document.documentElement.dataset.theme || 'dark'}; max-age=31536000; path=/; SameSite=Lax`;
                  } catch {
                    /* bo qua */
                  }
                  setCookieConsent(true);
                }}
              >
                {t.cookieAccept}
              </button>
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      <AnimatePresence>
        {legalOpen && (
          <>
            <motion.div
              className="dialog-overlay"
              initial={{ opacity: 0 }}
              animate={{ opacity: 1 }}
              exit={{ opacity: 0 }}
              transition={{ duration: 0.2 }}
              onClick={() => setLegalOpen(null)}
            />
            <motion.div
              className="dialog-content"
              role="dialog"
              aria-modal="true"
              aria-label={legalOpen === 'terms' ? t.termsTitle : legalOpen === 'privacy' ? t.privacyTitle : t.cookieTitle}
              initial={reduceMotion ? { opacity: 0 } : { opacity: 0, y: 14, scale: 0.98 }}
              animate={{ opacity: 1, y: 0, scale: 1 }}
              exit={
                reduceMotion
                  ? { opacity: 0 }
                  : { opacity: 0, y: 10, scale: 0.98, transition: { duration: 0.2, ease: [0.3, 0, 1, 1] } }
              }
              transition={{ duration: 0.32, ease: [0, 0, 0, 1] }}
            >
              <div className="dialog-head">
                <h2>{legalOpen === 'terms' ? t.termsTitle : legalOpen === 'privacy' ? t.privacyTitle : t.cookieTitle}</h2>
                <button
                  type="button"
                  className="icon-square"
                  aria-label={t.termsClose}
                  onClick={() => setLegalOpen(null)}
                >
                  <svg viewBox="0 0 24 24" aria-hidden="true">
                    <path d="M6 6l12 12M18 6L6 18" />
                  </svg>
                </button>
              </div>
              <div className="dialog-body">
                {(legalOpen === 'terms' ? t.termsSections : legalOpen === 'privacy' ? t.privacySections : t.cookieSections).map(([heading, body]) => (
                  <section key={heading}>
                    <h3>{heading}</h3>
                    <p>{body}</p>
                  </section>
                ))}
                <p className="muted small dialog-updated">{t.termsUpdated}</p>
              </div>
            </motion.div>
          </>
        )}
      </AnimatePresence>
    </>
  );
}
