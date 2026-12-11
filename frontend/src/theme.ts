import {
  createDarkTheme,
  createLightTheme,
  type BrandVariants,
  type Theme,
} from '@fluentui/react-components';

// Fluent UI 2 marka rampası, uygulama simgesindeki maviden (#2563EB = 80) üretildi.
const brand: BrandVariants = {
  10: '#050c22',
  20: '#09173f',
  30: '#0e2259',
  40: '#132d73',
  50: '#17388d',
  60: '#1c43a7',
  70: '#204fc6',
  80: '#2563eb',
  90: '#3a72ed',
  100: '#4f82ef',
  110: '#6592f1',
  120: '#7ba3f4',
  130: '#92b4f6',
  140: '#a8c5f8',
  150: '#bfd6fa',
  160: '#d6e6fd',
};

// Yaşlı kullanıcılar ve çocuklar için varsayılandan bir kademe büyük yazı.
const readable: Partial<Theme> = {
  fontFamilyBase: "'Segoe UI Variable Text', 'Segoe UI', system-ui, sans-serif",
  fontSizeBase200: '14px',
  fontSizeBase300: '15px',
  fontSizeBase400: '17px',
  fontSizeBase500: '21px',
  lineHeightBase200: '18px',
  lineHeightBase300: '22px',
  lineHeightBase400: '24px',
  lineHeightBase500: '28px',
};

export const lightTheme: Theme = { ...createLightTheme(brand), ...readable };

export const darkTheme: Theme = {
  ...createDarkTheme(brand),
  ...readable,
  colorBrandForeground1: brand[110],
  colorBrandForeground2: brand[120],
};
