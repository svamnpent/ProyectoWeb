// Formato de error que devuelve el GlobalExceptionHandler del backend.
export interface ApiError {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
  codigo?: string;
  requestId?: string;
  detalles?: { campo: string; mensaje: string }[];
}
