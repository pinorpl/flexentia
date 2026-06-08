"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { entitiesApi, EntityDefinitionResponse } from "@/lib/api";

export default function DashboardPage() {
  const [entities, setEntities] = useState<EntityDefinitionResponse[]>([]);
  const [loading, setLoading]   = useState(true);
  const [error, setError]       = useState("");

  useEffect(() => {
    entitiesApi
      .findAll()
      .then(setEntities)
      .catch((e: unknown) =>
        setError(e instanceof Error ? e.message : "Error al cargar datos"),
      )
      .finally(() => setLoading(false));
  }, []);

  const totalAttrs = entities.reduce((s, e) => s + e.attributes.length, 0);

  return (
    <>
      <div className="page-header">
        <div>
          <h1 className="page-title">Dashboard</h1>
          <p className="page-subtitle">Resumen general del sistema CMS</p>
        </div>
        <Link href="/dashboard/entities/new" className="btn btn-primary">
          + Nueva entidad
        </Link>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      {/* Stats */}
      <div className="stats-grid">
        <div className="stat-card">
          <div className="stat-label">Entidades definidas</div>
          <div className="stat-value">
            {loading ? <span className="spinner" /> : entities.length}
          </div>
        </div>
        <div className="stat-card">
          <div className="stat-label">Atributos totales</div>
          <div className="stat-value">
            {loading ? <span className="spinner" /> : totalAttrs}
          </div>
        </div>
        <div className="stat-card">
          <div className="stat-label">Servicios activos</div>
          <div className="stat-value">3</div>
        </div>
      </div>

      {/* Recent entities */}
      <div className="card">
        <div className="card-header">
          <span className="card-title">Entidades recientes</span>
          <Link href="/dashboard/entities" className="btn btn-secondary btn-sm">
            Ver todas
          </Link>
        </div>

        {loading ? (
          <div className="card-body flex items-center gap-2 text-muted text-sm">
            <span className="spinner" /> Cargando…
          </div>
        ) : entities.length === 0 ? (
          <div className="empty-state">
            <div className="empty-state-icon">📭</div>
            <div className="empty-state-title">Sin entidades</div>
            <div className="empty-state-desc">
              Todavía no hay entidades dinámicas creadas.
            </div>
            <Link href="/dashboard/entities/new" className="btn btn-primary">
              Crear primera entidad
            </Link>
          </div>
        ) : (
          <div className="table-wrapper">
            <table>
              <thead>
                <tr>
                  <th>Nombre</th>
                  <th>Atributos</th>
                  <th>Creada</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                {entities.slice(0, 5).map((entity) => (
                  <tr key={entity.id}>
                    <td className="font-semibold">{entity.name}</td>
                    <td>
                      <span className="badge badge-blue">
                        {entity.attributes.length}
                      </span>
                    </td>
                    <td className="text-muted text-sm">
                      {new Date(entity.createdAt).toLocaleDateString("es-AR")}
                    </td>
                    <td>
                      <Link
                        href={`/dashboard/entities/${entity.id}`}
                        className="btn btn-ghost btn-sm"
                      >
                        Ver →
                      </Link>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </>
  );
}
