/** Localization (i18n): English, Hindi and Gujarati for navigation, headings, status and actions. */
export type Lang = 'en' | 'hi' | 'gu';
export const LANGS: { code: Lang; label: string }[] = [
  { code: 'en', label: 'English' },
  { code: 'hi', label: 'हिन्दी' },
  { code: 'gu', label: 'ગુજરાતી' },
];

const en = {
  'nav.fleet': 'Fleet health',
  'nav.alerts': 'Alerts',
  'nav.comparison': 'Threshold vs fusion',
  'nav.models': 'Models',
  'nav.notifications': 'Notifications',
  'nav.admin': 'Administration',
  'nav.help': 'Help',
  'nav.users': 'Users and roles',
  'nav.reports': 'Reports',
  'nav.profile': 'My profile',
  'nav.signout': 'Sign out',
  'nav.language': 'Language',
  'fleet.sub': 'Live fused health index per asset · updates every 2 s',
  'kpi.assets': 'Assets with health index',
  'kpi.avg': 'Fleet average health',
  'kpi.critwatch': 'Critical · Watch',
  'kpi.open': 'Open explained alerts',
  'status.GOOD': 'Good',
  'status.WATCH': 'Watch',
  'status.CRITICAL': 'Critical',
  'status.STALE': 'Stale',
  'status.NO_DATA': 'No data',
  'alerts.title': 'Explained alerts',
  'alerts.sub': 'One alert per fault episode · drivers come from the fusion model itself',
  'btn.ack': 'Acknowledge',
  'btn.resolve': 'Resolve',
  'btn.export': 'Export CSV',
  'notifications.sub': 'One notification per opened alert',
  'admin.sub': 'Devices, audit trail and effective settings',
};
type Key = keyof typeof en;

const hi: Record<Key, string> = {
  'nav.fleet': 'फ्लीट स्वास्थ्य',
  'nav.alerts': 'अलर्ट',
  'nav.comparison': 'थ्रेशोल्ड बनाम फ्यूज़न',
  'nav.models': 'मॉडल',
  'nav.notifications': 'सूचनाएँ',
  'nav.admin': 'प्रशासन',
  'nav.help': 'सहायता',
  'nav.users': 'उपयोगकर्ता और भूमिकाएँ',
  'nav.reports': 'रिपोर्ट',
  'nav.profile': 'मेरी प्रोफ़ाइल',
  'nav.signout': 'साइन आउट',
  'nav.language': 'भाषा',
  'fleet.sub': 'प्रत्येक एसेट का लाइव स्वास्थ्य सूचकांक · हर 2 सेकंड में अपडेट',
  'kpi.assets': 'स्वास्थ्य सूचकांक वाले एसेट',
  'kpi.avg': 'फ्लीट का औसत स्वास्थ्य',
  'kpi.critwatch': 'गंभीर · निगरानी',
  'kpi.open': 'खुले अलर्ट',
  'status.GOOD': 'अच्छा',
  'status.WATCH': 'निगरानी',
  'status.CRITICAL': 'गंभीर',
  'status.STALE': 'पुराना डेटा',
  'status.NO_DATA': 'डेटा नहीं',
  'alerts.title': 'कारण सहित अलर्ट',
  'alerts.sub': 'प्रत्येक खराबी के लिए एक अलर्ट · कारण फ्यूज़न मॉडल से',
  'btn.ack': 'स्वीकार करें',
  'btn.resolve': 'समाधान करें',
  'btn.export': 'CSV निर्यात करें',
  'notifications.sub': 'हर खुले अलर्ट के लिए एक सूचना',
  'admin.sub': 'डिवाइस, ऑडिट लॉग और लागू सेटिंग',
};

const gu: Record<Key, string> = {
  'nav.fleet': 'ફ્લીટ આરોગ્ય',
  'nav.alerts': 'એલર્ટ',
  'nav.comparison': 'થ્રેશોલ્ડ વિરુદ્ધ ફ્યુઝન',
  'nav.models': 'મોડેલ',
  'nav.notifications': 'સૂચનાઓ',
  'nav.admin': 'વહીવટ',
  'nav.help': 'મદદ',
  'nav.users': 'વપરાશકર્તાઓ અને ભૂમિકાઓ',
  'nav.reports': 'રિપોર્ટ',
  'nav.profile': 'મારી પ્રોફાઇલ',
  'nav.signout': 'સાઇન આઉટ',
  'nav.language': 'ભાષા',
  'fleet.sub': 'દરેક એસેટનો લાઇવ આરોગ્ય સૂચકાંક · દર 2 સેકન્ડે અપડેટ',
  'kpi.assets': 'આરોગ્ય સૂચકાંક ધરાવતા એસેટ',
  'kpi.avg': 'ફ્લીટનું સરેરાશ આરોગ્ય',
  'kpi.critwatch': 'ગંભીર · નજર',
  'kpi.open': 'ખુલ્લા એલર્ટ',
  'status.GOOD': 'સારું',
  'status.WATCH': 'નજર',
  'status.CRITICAL': 'ગંભીર',
  'status.STALE': 'જૂનો ડેટા',
  'status.NO_DATA': 'ડેટા નથી',
  'alerts.title': 'કારણ સાથેના એલર્ટ',
  'alerts.sub': 'દરેક ખામી માટે એક એલર્ટ · કારણો ફ્યુઝન મોડેલમાંથી',
  'btn.ack': 'સ્વીકારો',
  'btn.resolve': 'ઉકેલો',
  'btn.export': 'CSV નિકાસ કરો',
  'notifications.sub': 'દરેક ખુલ્લા એલર્ટ માટે એક સૂચના',
  'admin.sub': 'ડિવાઇસ, ઓડિટ લોગ અને લાગુ સેટિંગ',
};

const dict: Record<Lang, Record<Key, string>> = { en, hi, gu };

function stored(): Lang {
  try {
    const v = window.localStorage.getItem('uc34.lang');
    return v === 'hi' || v === 'gu' ? v : 'en';
  } catch {
    return 'en';
  }
}

export const lang: Lang = stored();
document.documentElement.lang = lang;

export function t(key: Key): string {
  return dict[lang][key] ?? en[key];
}

/** The choice is a per-browser preference; the page reloads so every screen picks it up. */
export function setLang(l: Lang): void {
  try {
    window.localStorage.setItem('uc34.lang', l);
  } catch {
    /* storage unavailable: the choice lasts for this page only */
  }
  window.location.reload();
}
