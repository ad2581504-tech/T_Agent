import {
  createDarkTheme,
  createLightTheme,
  type BrandVariants,
  type Theme,
} from '@fluentui/react-components';

/*
 * T-Agent tasarım dili: Perplexity'ye benzer sade görünüm (bkz. docs/design-system.md).
 * Sıcak kırık beyaz zemin, koyu yazı ve tek vurgu rengi (koyu turkuaz #1A6873 = 80).
 * Beyaz yazı bu renk üzerinde 6.4:1, zemin üzerinde turkuaz yazı 6.2:1 kontrastlı.
 * Android uygulaması aynı renkleri kullanır.
 */
const brand: BrandVariants = {
  10: '#07191c',
  20: '#0a2429',
  30: '#0c3035',
  40: '#0f3b42',
  50: '#12464e',
  60: '#14525a',
  70: '#175d67',
  80: '#1a6873',
  90: '#337983',
  100: '#4d8a92',
  110: '#669aa2',
  120: '#80abb1',
  130: '#99bcc1',
  140: '#b3cdd0',
  150: '#ccdde0',
  160: '#e6eeef',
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
  colorNeutralForeground1: '#13343b',
  colorNeutralForeground2: '#4b585c',
  colorNeutralForeground3: '#5e6a6e',
  colorNeutralForeground4: '#6f7a7e',
  colorNeutralBackground1: '#ffffff',
  colorNeutralBackground2: '#fcfcf9',
  colorNeutralBackground3: '#f3f3ee',
  colorNeutralStroke1: '#8a908f',
  colorNeutralStroke2: '#dedcd5',
  colorNeutralStroke3: '#ebeae4',
  colorStrokeFocus2: '#1a6873',
  // Pasif düğme yazısı da okunsun (Fluent varsayılanı #bdbdbd, 1.8:1).
  colorNeutralForegroundDisabled: '#7a807f',
};

const darkBase: Theme = {
  ...createDarkTheme(brand),
  ...shape,
  // Koyu temada parlak turkuaz düğme, üzerinde koyu yazı (5.6:1).
  colorBrandBackground: '#32b8c6',
  colorBrandBackgroundHover: '#4cc5d1',
  colorBrandBackgroundPressed: '#2aa2ae',
  colorNeutralForegroundOnBrand: '#0f2a2f',
  colorBrandForeground1: '#5ccbd6',
  colorBrandForeground2: '#8adbe3',
  colorBrandForegroundLink: '#5ccbd6',
  colorNeutralForeground1: '#ecebe7',
  colorNeutralForeground2: '#b4b7b6',
  colorNeutralForeground3: '#a3a8aa',
  colorNeutralForeground4: '#8e9395',
  colorNeutralBackground1: '#202222',
  colorNeutralBackground2: '#191a1a',
  colorNeutralBackground3: '#151616',
  colorNeutralStroke1: '#6d7272',
  colorNeutralStroke2: '#343838',
  colorNeutralStroke3: '#2a2d2d',
  colorStrokeFocus2: '#5ccbd6',
  colorNeutralForegroundDisabled: '#8e9395',
};

/** Tema: açık/koyu ve normal/yaşlı modu. */
export function themeFor(dark: boolean, elder: boolean): Theme {
  return { ...(dark ? darkBase : lightBase), ...(elder ? elderType : normalType) };
}
