"use client";

import Link from "next/link";
import { useState, FormEvent } from "react";
import { useRouter } from "next/navigation";
import { entitiesApi } from "@/lib/api";

export default function NewEntityPage() {
  const router = useRouter();
  const [name, setName]       = useState("");
  const [error, setError]     = useState("");
  const [success, setSuccess] = useState("");
  const [loading, setLoading] = useState(false);

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setError("");
    setSuccess("");
    setLoading(true);
    try {
      const entity = await entitiesApi.create(name.trim());
      setSuccess(`Entidad "${entity.name}" creada correctamente.`);
      setTimeout(() => router.push(`/dashboard/entities/${entity.id}`), 1200);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Error al crear entidad");
    } finally {
      setLoading(false);
    }
  }

  return (
    <>
      {/* Breadcrumbs */}
      <div className="breadcrumbs">
        <Link href="/dashboard/entities">Entidades</Link>
        <span className="sep">/</span>
        <span className="current">Nueva</span>
      </div>

      <div className="page-header">
        <div>
          <h1 className="page-title">Nueva entidad</h1>
          <p className="page-subtitle">
            Define el nombre de la entidad dinámica. Podés agregar atributos
            luego.
          </p>
        </div>
      </div>

      <div className="card max-w-md">
        <div className="card-body">
          {error   && <div className="alert alert-error">{error}</div>}
          {success && <div className="alert alert-success">{success}</div>}

          <form onSubmit={handleSubmit}>
            <div className="form-group">
              <label htmlFor="name" className="form-label">
                Nombre de la entidad
              </label>
              <input
                id="name"
                type="text"
                className="form-input"
                placeholder="ej: producto, cliente, orden"
                required
                maxLength={100}
                value={name}
                onChange={(e) => setName(e.target.value)}
              />
              <span className="form-hint">
                Máx. 100 caracteres. Se recomienda usar nombres en singular.
              </span>
            </div>

            <div className="flex gap-3 mt-4">
              <button
                type="submit"
                className="btn btn-primary"
                disabled={loading}
              >
                {loading ? <><span className="spinner" /> Creando…</> : "Crear entidad"}
              </button>
              <Link href="/dashboard/entities" className="btn btn-secondary">
                Cancelar
              </Link>
            </div>
          </form>
        </div>
      </div>
    </>
  );
}
