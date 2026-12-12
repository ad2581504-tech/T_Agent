import {
  createDarkTheme,
  createLightTheme,
  type BrandVariants,
  type Theme,
} from '@fluentui/react-components';

/*
 * T-Agent tasarım sistemi "İznik" (bkz. docs/design-system.md).
 * Android uygulaması aynı renkleri ve aynı yazı tipini kullanır.
 *
 * Marka rengi kobalt #1C3F94 (= 80). Rampa bu tondan, açıklığı değiştirerek üretildi.
 */
const brand: BrandVariants = {
  10: '#050b1a',
  20: '#08122b',
  30: '#0b1a3d',
  40: '#0f214e',
  50: '#122960',
  60: '#153071',
  70: '#193883',
  80: '#1c3f94',
  90: '#2950ad',
  100: '#315ecb',
  110: '#4d75d4',
  120: '#6c8ddc',
  130: '#8ba4e3',
  140: '#a9bcea',
  150: '#c8d4f2',
  160: '#e6ecf9',
};

/*
 * Yaşlı kullanıcılar için: düşük görme için tasarlanmış Atkinson Hyperlegible Next,
 * varsayılandan iki kademe büyük yazı, rahat satır aralığı.
 */
const readable: Partial<Theme> = {
  fontFamilyBase: "'Atkinson Hyperlegible Next', 'Segoe UI', system-ui, sans-serif",
  fontSizeBase100: '13px',
  fontSizeBase200: '15px',
  fontSizeBase300: '17px',
  fontSizeBase400: '19px',
  fontSizeBase500: '22px',
  fontSizeBase600: '26px',
  lineHeightBase100: '18px',
  lineHeightBase200: '22px',
  lineHeightBase300: '26px',
  lineHeightBase400: '28px',
  lineHeightBase500: '30px',
  lineHeightBase600: '34px',
  borderRadiusMedium: '10px',
  borderRadiusLarge: '12px',
  borderRadiusXLarge: '16px',
};

export const lightTheme: Theme = {
  ...createLightTheme(brand),
  ...readable,
  colorNeutralForeground1: '#15213b',
  colorNeutralForeground2: '#4a5670',
  colorNeutralForeground3: '#525e78',
  colorNeutralForeground4: '#69748c',
  colorNeutralBackground1: '#ffffff',
  colorNeutralBackground2: '#f5f7fb',
  colorNeutralBackground3: '#eef2f8',
  colorNeutralStroke1: '#7d89a3',
  colorNeutralStroke2: '#d5dce8',
  colorNeutralStroke3: '#e4e9f1',
  colorStrokeFocus2: '#0b7a80',
};

export const darkTheme: Theme = {
  ...createDarkTheme(brand),
  ...readable,
  colorBrandBackground: brand[100],
  colorBrandBackgroundHover: brand[90],
  colorBrandBackgroundPressed: brand[80],
  colorBrandForeground1: '#9db7f5',
  colorBrandForeground2: '#b9cbf7',
  colorBrandForegroundLink: '#9db7f5',
  colorNeutralForeground1: '#e8edf7',
  colorNeutralForeground2: '#a9b4c9',
  colorNeutralForeground3: '#a1acc2',
  colorNeutralForeground4: '#8c97ad',
  colorNeutralBackground1: '#16203a',
  colorNeutralBackground2: '#121b31',
  colorNeutralBackground3: '#0d1424',
  colorNeutralStroke1: '#56627f',
  colorNeutralStroke2: '#2b3756',
  colorNeutralStroke3: '#222d48',
  colorStrokeFocus2: '#5fd0cf',
};
