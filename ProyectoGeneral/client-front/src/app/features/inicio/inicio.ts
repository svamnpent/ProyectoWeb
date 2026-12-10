import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { Categoria, Producto } from '../../core/models/catalogo.model';
import { AuthService } from '../../core/services/auth.service';
import { CarritoService } from '../../core/services/carrito.service';
import { CategoriaService } from '../../core/services/categoria.service';
import { ProductoService } from '../../core/services/producto.service';
import { mensajeDeError } from '../../core/utils/http-error';
import { ProductoCard } from '../../shared/producto-card/producto-card';

interface Aviso {
  tipo: 'exito' | 'error';
  texto: string;
}

export type OrdenCatalogo =
  | 'predeterminado'
  | 'precio-asc'
  | 'precio-desc'
  | 'nombre-asc'
  | 'disponibles';

@Component({
  selector: 'app-inicio',
  imports: [ProductoCard, RouterLink],
  templateUrl: './inicio.html',
  styleUrl: './inicio.scss',
})
export class Inicio {
  private readonly productoService = inject(ProductoService);
  private readonly categoriaService = inject(CategoriaService);
  private readonly carrito = inject(CarritoService);
  protected readonly auth = inject(AuthService);

  protected readonly productos = signal<Producto[]>([]);
  protected readonly categorias = signal<Categoria[]>([]);
  protected readonly cargando = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly aviso = signal<Aviso | null>(null);

  protected readonly categoriaSeleccionada = signal<number | null>(null);
  protected readonly busqueda = signal('');
  protected readonly orden = signal<OrdenCatalogo>('predeterminado');
  protected readonly esqueletos = [1, 2, 3, 4, 5, 6, 7, 8];

  protected readonly hayImagenesDemo = computed(() =>
    this.productos().some((producto) => producto.imagenUrl?.startsWith('/catalogo-demo/v1/')),
  );
  protected readonly totalDisponibles = computed(
    () => this.productos().filter((producto) => producto.stock > 0).length,
  );
  protected readonly hayFiltrosActivos = computed(
    () =>
      this.categoriaSeleccionada() !== null ||
      this.busqueda().trim() !== '' ||
      this.orden() !== 'predeterminado',
  );

  /** Filtra en el cliente por categoría/texto y ordena según el criterio elegido. */
  protected readonly productosFiltrados = computed(() => {
    const categoriaId = this.categoriaSeleccionada();
    const texto = this.busqueda().trim().toLowerCase();
    const ordenActual = this.orden();

    const filtrados = this.productos().filter((p) => {
      const coincideCategoria = categoriaId === null || p.categoria.id === categoriaId;
      const coincideTexto =
        texto === '' ||
        p.nombre.toLowerCase().includes(texto) ||
        (p.marca ?? '').toLowerCase().includes(texto);
      return coincideCategoria && coincideTexto;
    });

    if (ordenActual === 'predeterminado') {
      return filtrados;
    }

    return [...filtrados].sort((a, b) => {
      switch (ordenActual) {
        case 'precio-asc':
          return a.precio - b.precio;
        case 'precio-desc':
          return b.precio - a.precio;
        case 'nombre-asc':
          return a.nombre.localeCompare(b.nombre, 'es');
        case 'disponibles':
          return Number(b.stock > 0) - Number(a.stock > 0) || b.stock - a.stock;
      }
    });
  });

  private temporizadorAviso?: ReturnType<typeof setTimeout>;

  constructor() {
    inject(DestroyRef).onDestroy(() => clearTimeout(this.temporizadorAviso));
    this.cargar();
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.error.set(null);

    forkJoin({
      productos: this.productoService.listar(),
      categorias: this.categoriaService.listar(),
    }).subscribe({
      next: ({ productos, categorias }) => {
        this.productos.set(productos);
        this.categorias.set(categorias);
        this.cargando.set(false);
      },
      error: (e) => {
        this.error.set(mensajeDeError(e, 'No se pudo cargar el catálogo'));
        this.cargando.set(false);
      },
    });
  }

  protected seleccionarCategoria(id: number | null): void {
    this.categoriaSeleccionada.set(id);
  }

  protected alBuscar(evento: Event): void {
    this.busqueda.set((evento.target as HTMLInputElement).value);
  }

  protected alOrdenar(evento: Event): void {
    this.orden.set((evento.target as HTMLSelectElement).value as OrdenCatalogo);
  }

  protected limpiarFiltros(): void {
    this.categoriaSeleccionada.set(null);
    this.busqueda.set('');
    this.orden.set('predeterminado');
  }

  protected agregarAlCarrito(producto: Producto): void {
    if (this.carrito.agregar(producto)) {
      this.mostrarAviso({ tipo: 'exito', texto: `${producto.nombre} se agregó al carrito` });
    } else {
      this.mostrarAviso({
        tipo: 'error',
        texto: `No hay más unidades disponibles de ${producto.nombre}`,
      });
    }
  }

  private mostrarAviso(aviso: Aviso): void {
    clearTimeout(this.temporizadorAviso);
    this.aviso.set(aviso);
    this.temporizadorAviso = setTimeout(() => this.aviso.set(null), 3000);
  }
}
