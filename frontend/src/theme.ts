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

const shape: Partial<Theme> = {
  borderRadiusMedium: '10px',
  borderRadiusLarge: '12px',
  borderRadiusXLarge: '16px',
};

/*
 * Normal mod: Gemini'deki gibi Google Sans Flex, sade ve tanıdık boyutlar
 * (gövde 16 px).
 */
const normalType: Partial<Theme> = {
  fontFamilyBase: "'Google Sans Flex', 'Segoe UI', system-ui, sans-serif",
  fontSizeBase100: '12px',
  fontSizeBase200: '14px',
  fontSizeBase300: '16px',
  fontSizeBase400: '18px',
  fontSizeBase500: '22px',
  fontSizeBase600: '26px',
  lineHeightBase100: '16px',
  lineHeightBase200: '20px',
  lineHeightBase300: '24px',
  lineHeightBase400: '26px',
  lineHeightBase500: '30px',
  lineHeightBase600: '34px',
};

/*
 * Yaşlı modu: düşük görme için tasarlanmış Atkinson Hyperlegible Next,
 * normalden belirgin büyük yazı (gövde 20 px), rahat satır aralığı.
 */
const elderType: Partial<Theme> = {
  fontFamilyBase: "'Atkinson Hyperlegible Next', 'Segoe UI', system-ui, sans-serif",
  fontSizeBase100: '15px',
  fontSizeBase200: '17px',
  fontSizeBase300: '20px',
  fontSizeBase400: '22px',
  fontSizeBase500: '26px',
  fontSizeBase600: '30px',
  lineHeightBase100: '20px',
  lineHeightBase200: '24px',
  lineHeightBase300: '30px',
  lineHeightBase400: '32px',
  lineHeightBase500: '34px',
  lineHeightBase600: '38px',
  fontWeightSemibold: 700,
};

const lightBase: Theme = {
  ...createLightTheme(brand),
  ...shape,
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

const darkBase: Theme = {
  ...createDarkTheme(brand),
  ...shape,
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

/** Tema: açık/koyu ve normal/yaşlı modu. */
export function themeFor(dark: boolean, elder: boolean): Theme {
  return { ...(dark ? darkBase : lightBase), ...(elder ? elderType : normalType) };
}
