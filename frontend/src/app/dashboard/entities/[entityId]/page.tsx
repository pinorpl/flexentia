"use client";

import Link from "next/link";
import { use, useEffect, useState } from "react";
import {
  entitiesApi,
  recordsApi,
  EntityDefinitionResponse,
  DynamicRecordResponse,
} from "@/lib/api";

const DATA_TYPES = ["STRING", "NUMBER", "BOOLEAN", "DATE"] as const;
type DataType = (typeof DATA_TYPES)[number];

const TYPE_BADGE: Record<DataType, string> = {
  STRING:  "badge-blue",
  NUMBER:  "badge-orange",
  BOOLEAN: "badge-purple",
  DATE:    "badge-green",
};

export default function EntityDetailPage({
  params,
}: {
  params: Promise<{ entityId: string }>;
}) {
  const { entityId } = use(params);

  const [entity, setEntity]   = useState<EntityDefinitionResponse | null>(null);
  const [records, setRecords] = useState<DynamicRecordResponse[]>([]);
  const [loadingEntity, setLoadingEntity] = useState(true);
  const [loadingRecords, setLoadingRecords] = useState(true);
  const [error, setError]     = useState("");

  // Add-attribute form state
  const [attrName, setAttrName]     = useState("");
  const [attrType, setAttrType]     = useState<DataType>("STRING");
  const [attrRequired, setAttrRequired] = useState(false);
  const [attrError, setAttrError]   = useState("");
  const [attrSuccess, setAttrSuccess] = useState("");
  const [attrLoading, setAttrLoading] = useState(false);

  // Load entity definition
  useEffect(() => {
    entitiesApi
      .findById(entityId)
      .then((e) => {
        setEntity(e);
        // Load records by entity name
        return recordsApi.findAll(e.name);
      })
      .then(setRecords)
      .catch((e: unknown) =>
        setError(e instanceof Error ? e.message : "Error al cargar entidad"),
      )
      .finally(() => {
        setLoadingEntity(false);
        setLoadingRecords(false);
      });
  }, [entityId]);

  async function handleAddAttribute(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setAttrError("");
    setAttrSuccess("");
    setAttrLoading(true);
    try {
      const attr = await entitiesApi.addAttribute(
        entityId,
        attrName.trim(),
        attrType,
        attrRequired,
      );
      setAttrSuccess(`Atributo "${attr.attributeName}" agregado.`);
      setAttrName("");
      setAttrType("STRING");
      setAttrRequired(false);
      // Refresh entity
      const updated = await entitiesApi.findById(entityId);
      setEntity(updated);
    } catch (err) {
      setAttrError(err instanceof Error ? err.message : "Error al agregar atributo");
    } finally {
      setAttrLoading(false);
    }
  }

  if (loadingEntity) {
    return (
      <div className="flex items-center gap-2 text-muted text-sm" style={{ marginTop: "2rem" }}>
        <span className="spinner" /> Cargando entidad…
      </div>
    );
  }

  if (error || !entity) {
    return <div className="alert alert-error">{error || "Entidad no encontrada"}</div>;
  }

  return (
    <>
      {/* Breadcrumbs */}
      <div className="breadcrumbs">
        <Link href="/dashboard/entities">Entidades</Link>
        <span className="sep">/</span>
        <span className="current">{entity.name}</span>
      </div>

      <div className="page-header">
        <div>
          <h1 className="page-title">{entity.name}</h1>
          <p className="page-subtitle text-muted" style={{ fontFamily: "var(--font-mono)", fontSize: "0.8125rem" }}>
            {entity.id}
          </p>
        </div>
        <Link
          href={`/dashboard/entities/${entityId}/records/new`}
          className="btn btn-primary"
        >
          + Nuevo registro
        </Link>
      </div>

      {/* ── Attributes ─────────────────────────────────────────────────── */}
      <div className="card mb-6">
        <div className="card-header">
          <span className="card-title">Atributos</span>
          <span className="badge badge-gray">{entity.attributes.length}</span>
        </div>

        {entity.attributes.length === 0 ? (
          <div className="card-body text-muted text-sm">
            Esta entidad todavía no tiene atributos definidos.
          </div>
        ) : (
          <div className="table-wrapper">
            <table>
              <thead>
                <tr>
                  <th>Nombre</th>
                  <th>Tipo</th>
                  <th>Requerido</th>
                  <th>ID</th>
                </tr>
              </thead>
              <tbody>
                {entity.attributes.map((attr) => (
                  <tr key={attr.id}>
                    <td className="font-semibold">{attr.attributeName}</td>
                    <td>
                      <span className={`badge ${TYPE_BADGE[attr.dataType]}`}>
                        {attr.dataType}
                      </span>
                    </td>
                    <td>
                      {attr.required ? (
                        <span className="badge badge-orange">Sí</span>
                      ) : (
                        <span className="text-muted text-sm">No</span>
                      )}
                    </td>
                    <td className="font-mono text-muted">
                      {attr.id.substring(0, 8)}…
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {/* Add attribute form */}
        <div className="card-footer">
          <p className="text-sm font-semibold" style={{ marginBottom: "0.75rem" }}>
            Agregar atributo
          </p>

          {attrError   && <div className="alert alert-error">{attrError}</div>}
          {attrSuccess && <div className="alert alert-success">{attrSuccess}</div>}

          <form onSubmit={handleAddAttribute}>
            <div
              className="flex flex-wrap gap-3 items-end"
              style={{ flexWrap: "wrap" }}
            >
              <div className="form-group" style={{ flex: "2 1 160px", marginBottom: 0 }}>
                <label className="form-label" htmlFor="attrName">Nombre</label>
                <input
                  id="attrName"
                  type="text"
                  className="form-input"
                  placeholder="ej: precio"
                  required
                  maxLength={100}
                  value={attrName}
                  onChange={(e) => setAttrName(e.target.value)}
                />
              </div>

              <div className="form-group" style={{ flex: "1 1 120px", marginBottom: 0 }}>
                <label className="form-label" htmlFor="attrType">Tipo</label>
                <select
                  id="attrType"
                  className="form-select"
                  value={attrType}
                  onChange={(e) => setAttrType(e.target.value as DataType)}
                >
                  {DATA_TYPES.map((t) => (
                    <option key={t} value={t}>{t}</option>
                  ))}
                </select>
              </div>

              <div
                className="form-group"
                style={{ flex: "0 0 auto", marginBottom: 0, paddingBottom: "1px" }}
              >
                <label className="form-checkbox-label">
                  <input
                    type="checkbox"
                    checked={attrRequired}
                    onChange={(e) => setAttrRequired(e.target.checked)}
                  />
                  Requerido
                </label>
              </div>

              <button
                type="submit"
                className="btn btn-primary btn-sm"
                disabled={attrLoading}
                style={{ marginBottom: "1px" }}
              >
                {attrLoading ? <span className="spinner" /> : "Agregar"}
              </button>
            </div>
          </form>
        </div>
      </div>

      {/* ── Records ────────────────────────────────────────────────────── */}
      <div className="card">
        <div className="card-header">
          <span className="card-title">Registros</span>
          <div className="flex items-center gap-2">
            <span className="badge badge-gray">
              {loadingRecords ? "…" : records.length}
            </span>
            <Link
              href={`/dashboard/entities/${entityId}/records/new`}
              className="btn btn-secondary btn-sm"
            >
              + Nuevo
            </Link>
          </div>
        </div>

        {loadingRecords ? (
          <div className="card-body flex items-center gap-2 text-muted text-sm">
            <span className="spinner" /> Cargando registros…
          </div>
        ) : records.length === 0 ? (
          <div className="empty-state">
            <div className="empty-state-icon">📄</div>
            <div className="empty-state-title">Sin registros</div>
            <div className="empty-state-desc">
              No hay registros para esta entidad todavía.
            </div>
            <Link
              href={`/dashboard/entities/${entityId}/records/new`}
              className="btn btn-primary"
            >
              Crear primer registro
            </Link>
          </div>
        ) : (
          <div className="table-wrapper">
            <table>
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Propiedades</th>
                  <th>Core Record ID</th>
                  <th>Creado</th>
                </tr>
              </thead>
              <tbody>
                {records.map((rec) => (
                  <tr key={rec.id}>
                    <td className="font-mono text-muted">
                      {rec.id.substring(0, 8)}…
                    </td>
                    <td>
                      <div className="json-preview">
                        {JSON.stringify(rec.properties, null, 2)}
                      </div>
                    </td>
                    <td className="font-mono text-muted text-xs">
                      {rec.coreRecordId
                        ? rec.coreRecordId.substring(0, 8) + "…"
                        : <span className="text-muted">—</span>}
                    </td>
                    <td className="text-muted text-sm">
                      {new Date(rec.createdAt).toLocaleString("es-AR", {
                        day: "2-digit",
                        month: "short",
                        hour: "2-digit",
                        minute: "2-digit",
                      })}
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
