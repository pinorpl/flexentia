"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { entitiesApi, EntityDefinitionResponse } from "@/lib/api";

export default function EntitiesPage() {
  const [entities, setEntities] = useState<EntityDefinitionResponse[]>([]);
  const [loading, setLoading]   = useState(true);
  const [error, setError]       = useState("");

  useEffect(() => {
    entitiesApi
      .findAll()
      .then(setEntities)
      .catch((e: unknown) =>
        setError(e instanceof Error ? e.message : "Error al cargar entidades"),
      )
      .finally(() => setLoading(false));
  }, []);

  return (
    <>
      <div className="page-header">
        <div>
          <h1 className="page-title">Entidades</h1>
          <p className="page-subtitle">
            Definiciones de entidades dinámicas y sus atributos
          </p>
        </div>
        <Link href="/dashboard/entities/new" className="btn btn-primary">
          + Nueva entidad
        </Link>
      </div>

      {error && <div className="alert alert-error">{error}</div>}

      <div className="card">
        {loading ? (
          <div className="card-body flex items-center gap-2 text-muted text-sm">
            <span className="spinner" /> Cargando entidades…
          </div>
        ) : entities.length === 0 ? (
          <div className="empty-state">
            <div className="empty-state-icon">◫</div>
            <div className="empty-state-title">No hay entidades</div>
            <div className="empty-state-desc">
              Creá la primera entidad dinámica para empezar a gestionar datos.
            </div>
            <Link href="/dashboard/entities/new" className="btn btn-primary">
              Crear entidad
            </Link>
          </div>
        ) : (
          <div className="table-wrapper">
            <table>
              <thead>
                <tr>
                  <th>Nombre</th>
                  <th>ID</th>
                  <th>Atributos</th>
                  <th>Creada</th>
                  <th></th>
                </tr>
              </thead>
              <tbody>
                {entities.map((entity) => (
                  <tr key={entity.id}>
                    <td>
                      <span className="font-semibold">{entity.name}</span>
                    </td>
                    <td>
                      <span className="font-mono text-muted">
                        {entity.id.substring(0, 8)}…
                      </span>
                    </td>
                    <td>
                      <span className="badge badge-blue">
                        {entity.attributes.length}
                      </span>
                    </td>
                    <td className="text-muted text-sm">
                      {new Date(entity.createdAt).toLocaleDateString("es-AR", {
                        day: "2-digit",
                        month: "short",
                        year: "numeric",
                      })}
                    </td>
                    <td>
                      <Link
                        href={`/dashboard/entities/${entity.id}`}
                        className="btn btn-secondary btn-sm"
                      >
                        Gestionar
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
