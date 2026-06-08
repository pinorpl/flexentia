"use client";

import Link from "next/link";
import { use, useEffect, useState, FormEvent } from "react";
import { useRouter } from "next/navigation";
import { entitiesApi, recordsApi, EntityDefinitionResponse } from "@/lib/api";

const DEFAULT_JSON = "{\n  \n}";

export default function NewRecordPage({
  params,
}: {
  params: Promise<{ entityId: string }>;
}) {
  const { entityId } = use(params);
  const router = useRouter();

  const [entity, setEntity]           = useState<EntityDefinitionResponse | null>(null);
  const [loadingEntity, setLoadingEntity] = useState(true);
  const [jsonText, setJsonText]       = useState(DEFAULT_JSON);
  const [coreRecordId, setCoreRecordId] = useState("");
  const [jsonError, setJsonError]     = useState("");
  const [error, setError]             = useState("");
  const [loading, setLoading]         = useState(false);

  useEffect(() => {
    entitiesApi
      .findById(entityId)
      .then(setEntity)
      .catch((e: unknown) =>
        setError(e instanceof Error ? e.message : "Error al cargar entidad"),
      )
      .finally(() => setLoadingEntity(false));
  }, [entityId]);

  function validateJson(text: string): Record<string, unknown> | null {
    try {
      const parsed = JSON.parse(text);
      if (typeof parsed !== "object" || parsed === null || Array.isArray(parsed)) {
        setJsonError("Las propiedades deben ser un objeto JSON válido { … }");
        return null;
      }
      setJsonError("");
      return parsed as Record<string, unknown>;
    } catch {
      setJsonError("JSON inválido — revisá la sintaxis");
      return null;
    }
  }

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError("");

    const properties = validateJson(jsonText);
    if (!properties) return;

    setLoading(true);
    try {
      await recordsApi.create(
        entity!.name,
        properties,
        coreRecordId.trim() || undefined,
      );
      router.push(`/dashboard/entities/${entityId}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Error al crear registro");
    } finally {
      setLoading(false);
    }
  }

  if (loadingEntity) {
    return (
      <div className="flex items-center gap-2 text-muted text-sm" style={{ marginTop: "2rem" }}>
        <span className="spinner" /> Cargando…
      </div>
    );
  }

  if (error && !entity) {
    return <div className="alert alert-error">{error}</div>;
  }

  return (
    <>
      {/* Breadcrumbs */}
      <div className="breadcrumbs">
        <Link href="/dashboard/entities">Entidades</Link>
        <span className="sep">/</span>
        <Link href={`/dashboard/entities/${entityId}`}>{entity?.name}</Link>
        <span className="sep">/</span>
        <span className="current">Nuevo registro</span>
      </div>

      <div className="page-header">
        <div>
          <h1 className="page-title">Nuevo registro</h1>
          <p className="page-subtitle">
            Entidad: <strong>{entity?.name}</strong>
          </p>
        </div>
      </div>

      <div className="card max-w-md">
        <div className="card-body">
          {error && <div className="alert alert-error">{error}</div>}

          {/* Attribute reference */}
          {entity && entity.attributes.length > 0 && (
            <div style={{ marginBottom: "1.25rem" }}>
              <p className="text-sm font-semibold" style={{ marginBottom: "0.5rem" }}>
                Atributos definidos
              </p>
              <div className="flex flex-wrap gap-2">
                {entity.attributes.map((attr) => (
                  <span key={attr.id} className="badge badge-gray">
                    {attr.attributeName}
                    {attr.required && " *"}
                  </span>
                ))}
              </div>
              <p className="form-hint mt-2">
                * Requerido. Las propiedades se almacenan como JSONB — podés incluir
                cualquier campo adicional.
              </p>
            </div>
          )}

          <form onSubmit={handleSubmit}>
            {/* Properties JSON */}
            <div className="form-group">
              <label htmlFor="properties" className="form-label">
                Propiedades <span style={{ color: "var(--clr-error)" }}>*</span>
              </label>
              <textarea
                id="properties"
                className="form-textarea"
                spellCheck={false}
                style={{ minHeight: "180px" }}
                value={jsonText}
                onChange={(e) => {
                  setJsonText(e.target.value);
                  if (jsonError) validateJson(e.target.value);
                }}
                onBlur={() => validateJson(jsonText)}
              />
              {jsonError ? (
                <span className="form-hint" style={{ color: "var(--clr-error)" }}>
                  {jsonError}
                </span>
              ) : (
                <span className="form-hint">
                  Objeto JSON con los datos del registro.
                </span>
              )}
            </div>

            {/* Optional coreRecordId */}
            <div className="form-group">
              <label htmlFor="coreRecordId" className="form-label">
                Core Record ID{" "}
                <span className="text-muted" style={{ fontWeight: 400 }}>(opcional)</span>
              </label>
              <input
                id="coreRecordId"
                type="text"
                className="form-input font-mono"
                placeholder="UUID del registro en otro microservicio"
                value={coreRecordId}
                onChange={(e) => setCoreRecordId(e.target.value)}
              />
              <span className="form-hint">
                Vincula este registro con una entidad de otro servicio.
              </span>
            </div>

            <div className="flex gap-3 mt-4">
              <button
                type="submit"
                className="btn btn-primary"
                disabled={loading || !!jsonError}
              >
                {loading ? <><span className="spinner" /> Guardando…</> : "Crear registro"}
              </button>
              <Link
                href={`/dashboard/entities/${entityId}`}
                className="btn btn-secondary"
              >
                Cancelar
              </Link>
            </div>
          </form>
        </div>
      </div>
    </>
  );
}
