import validar from 'card-validator';
import { TarjetaPrueba } from '../models/venta.model';

export const TARJETAS_PRUEBA = {
  VISA_PRUEBA: { numero: '4242424242424242', etiqueta: 'Visa terminada en 4242 · aprobada' },
  MASTERCARD_PRUEBA: { numero: '5555555555554444', etiqueta: 'Mastercard terminada en 4444 · aprobada' },
  VISA_RECHAZADA: { numero: '4000000000000002', etiqueta: 'Visa terminada en 0002 · rechazada' },
  VISA_INDISPONIBLE: { numero: '4000000000000119', etiqueta: 'Visa terminada en 0119 · sin conexión' },
} satisfies Record<TarjetaPrueba, { numero: string; etiqueta: string }>;

export interface CamposTarjeta {
  numero: string;
  vencimiento: string;
  cvc: string;
}

export function validarTarjetaPrueba(datos: CamposTarjeta): { token: TarjetaPrueba } | { error: string } {
  const numero = datos.numero.replace(/[\s-]/g, '');
  const token = (Object.keys(TARJETAS_PRUEBA) as TarjetaPrueba[])
    .find((id) => TARJETAS_PRUEBA[id].numero === numero);
  if (!token || !validar.number(numero).isValid) {
    return { error: 'Selecciona una tarjeta ficticia de la lista o escribe su número de prueba.' };
  }
  if (!validar.expirationDate(datos.vencimiento).isValid) {
    return { error: 'Ingresa una fecha vigente en formato MM/AA.' };
  }
  if (!validar.cvv(datos.cvc, 3).isValid) {
    return { error: 'El código de seguridad de prueba debe tener tres dígitos.' };
  }
  return { token };
}
