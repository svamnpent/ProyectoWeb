import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import { CheckoutRequest, Venta, VentaRequest } from '../models/venta.model';

@Injectable({ providedIn: 'root' })
export class VentaService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiUrl}/ventas`;

  confirmarPago(solicitud: CheckoutRequest): Observable<Venta> {
    return this.http.post<Venta>(`${environment.apiUrl}/pagos/checkout`, solicitud);
  }

  /** Registra una venta directa en instalaciones con la ruta heredada habilitada. */
  crear(solicitud: VentaRequest): Observable<Venta> {
    return this.http.post<Venta>(this.apiUrl, solicitud);
  }

  /** Solo el dueño de la venta o el personal de la tienda pueden consultarla. */
  obtener(id: number): Observable<Venta> {
    return this.http.get<Venta>(`${this.apiUrl}/${id}`);
  }

  /** Historial de compras del usuario autenticado, de la más reciente a la más antigua. */
  mias(): Observable<Venta[]> {
    return this.http.get<Venta[]>(`${this.apiUrl}/mias`);
  }
}
