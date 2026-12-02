import { environment } from '../../../environments/environment';

const MEDIA = /^\/media\/[a-f0-9]{64}\/(?:192|384|768|1200)\.jpg$/;
const WIDTHS = [192, 384, 768, 1200] as const;
type Width = (typeof WIDTHS)[number];

export function imagenCatalogo(url: string, ancho: Width): string {
  if (!MEDIA.test(url)) return url;
  const path = url.replace(/\d+\.jpg$/, `${ancho}.jpg`);
  return environment.apiUrl.startsWith('http') ? new URL(path, environment.apiUrl).href : path;
}

export function tamanosImagen(url: string): string | null {
  if (!MEDIA.test(url)) return null;
  return WIDTHS.map((width) => `${imagenCatalogo(url, width)} ${width}w`).join(', ');
}
