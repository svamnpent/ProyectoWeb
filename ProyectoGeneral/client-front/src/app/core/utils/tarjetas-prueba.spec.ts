import { TARJETAS_PRUEBA, validarTarjetaPrueba } from './tarjetas-prueba';

describe('validarTarjetaPrueba', () => {
  const vencimiento = `12/${String(new Date().getFullYear() + 2).slice(-2)}`;
  it('produce solo el token esperado para cada tarjeta ficticia', () => {
    for (const [token, tarjeta] of Object.entries(TARJETAS_PRUEBA)) {
      expect(validarTarjetaPrueba({ numero: tarjeta.numero, vencimiento, cvc: '123' }))
        .toEqual({ token });
    }
  });

  it('rechaza números ajenos a las pruebas y los datos inválidos', () => {
    const visa = { numero: TARJETAS_PRUEBA.VISA_PRUEBA.numero, vencimiento, cvc: '123' };
    expect(validarTarjetaPrueba({ ...visa, numero: '4111111111111111' })).toHaveProperty('error');
    expect(validarTarjetaPrueba({ ...visa, vencimiento: '13/99' })).toHaveProperty('error');
    expect(validarTarjetaPrueba({ ...visa, cvc: '12' })).toHaveProperty('error');
  });
});
