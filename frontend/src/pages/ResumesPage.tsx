import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError } from '../api/client';
import { api } from '../api/endpoints';
import type { SkillCategory } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../components/ToastProvider';
import { EmptyState, ErrorState, SkeletonCard } from '../components/UiStates';

export function ResumesPage() {
  const { user } = useAuth();
  const { pushToast } = useToast();
  const queryClient = useQueryClient();

  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [dragOver, setDragOver] = useState(false);
  const [skillName, setSkillName] = useState('');
  const [skillCategory, setSkillCategory] = useState<SkillCategory>('LANGUAGE');
  const [projTitle, setProjTitle] = useState('');
  const [projDesc, setProjDesc] = useState('');
  const [projTech, setProjTech] = useState('');
  const [summaryDraft, setSummaryDraft] = useState<string | null>(null);
  const [yearsDraft, setYearsDraft] = useState<string | null>(null);

  const listQuery = useQuery({
    queryKey: ['resumes', 'list'],
    queryFn: api.resumes.list,
    refetchInterval: (q) =>
      q.state.data?.some((r) => r.parseStatus === 'PENDING' || r.parseStatus === 'PROCESSING') ? 2000 : false,
  });

  const activeId = selectedId ?? listQuery.data?.find((r) => r.active)?.id ?? listQuery.data?.[0]?.id ?? null;

  const detailQuery = useQuery({
    queryKey: ['resumes', 'detail', activeId],
    queryFn: () => api.resumes.get(activeId!),
    enabled: Boolean(activeId),
    refetchInterval: (q) =>
      q.state.data?.parseStatus === 'PENDING' || q.state.data?.parseStatus === 'PROCESSING' ? 2000 : false,
  });

  const uploadMutation = useMutation({
    mutationFn: api.resumes.upload,
    onSuccess: (res) => {
      setSelectedId(res.resumeId);
      queryClient.invalidateQueries({ queryKey: ['resumes'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      pushToast('Resume uploaded! Extracting skills and projects…', 'success');
    },
    onError: (err) => pushToast(err instanceof ApiError ? err.message : 'Upload failed.', 'error'),
  });

  const addSkillMutation = useMutation({
    mutationFn: (vars: { id: string; name: string; category: SkillCategory }) =>
      api.resumes.addSkill(vars.id, { name: vars.name, category: vars.category }),
    onSuccess: () => {
      setSkillName('');
      queryClient.invalidateQueries({ queryKey: ['resumes'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
    },
    onError: (err) => pushToast(err instanceof ApiError ? err.message : 'Could not add skill.', 'error'),
  });

  const deleteSkillMutation = useMutation({
    mutationFn: (vars: { id: string; skillId: string }) => api.resumes.deleteSkill(vars.id, vars.skillId),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['resumes'] }),
    onError: () => pushToast('Could not remove skill.', 'error'),
  });

  const addProjectMutation = useMutation({
    mutationFn: (vars: { id: string; title: string; description: string; technologies: string[] }) =>
      api.resumes.addProject(vars.id, {
        title: vars.title,
        description: vars.description,
        technologies: vars.technologies,
        highlights: [],
      }),
    onSuccess: () => {
      setProjTitle('');
      setProjDesc('');
      setProjTech('');
      queryClient.invalidateQueries({ queryKey: ['resumes'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      pushToast('Project added.', 'success');
    },
    onError: (err) => pushToast(err instanceof ApiError ? err.message : 'Could not add project.', 'error'),
  });

  const deleteProjectMutation = useMutation({
    mutationFn: (vars: { id: string; projectId: string }) => api.resumes.deleteProject(vars.id, vars.projectId),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['resumes'] }),
  });

  const saveProfileMutation = useMutation({
    mutationFn: (vars: { id: string; summary?: string; experienceYears?: number }) =>
      api.resumes.updateProfile(vars.id, { summary: vars.summary, experienceYears: vars.experienceYears }),
    onSuccess: () => {
      setSummaryDraft(null);
      setYearsDraft(null);
      queryClient.invalidateQueries({ queryKey: ['resumes'] });
      pushToast('Profile saved.', 'success');
    },
    onError: () => pushToast('Could not save profile.', 'error'),
  });

  const deleteResumeMutation = useMutation({
    mutationFn: api.resumes.remove,
    onSuccess: () => {
      setSelectedId(null);
      queryClient.invalidateQueries({ queryKey: ['resumes'] });
      queryClient.invalidateQueries({ queryKey: ['dashboard'] });
      pushToast('Resume deleted.', 'info');
    },
  });

  const handleFile = (file?: File | null) => {
    if (!file) return;
    if (!/\.(pdf|docx)$/i.test(file.name)) {
      pushToast('Only PDF (.pdf) and Word (.docx) files are accepted.', 'error');
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      pushToast('Resume must be 5 MB or smaller.', 'error');
      return;
    }
    uploadMutation.mutate(file);
  };

  const detail = detailQuery.data;

  const onAddSkill = (e: FormEvent) => {
    e.preventDefault();
    if (!detail || !skillName.trim()) return;
    addSkillMutation.mutate({ id: detail.id, name: skillName.trim(), category: skillCategory });
  };

  const onAddProject = (e: FormEvent) => {
    e.preventDefault();
    if (!detail || !projTitle.trim() || !projDesc.trim()) return;
    addProjectMutation.mutate({
      id: detail.id,
      title: projTitle.trim(),
      description: projDesc.trim(),
      technologies: projTech.split(',').map((t) => t.trim()).filter(Boolean),
    });
  };

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>Resume &amp; Profile</h1>
          <p>Upload a PDF or DOCX resume (max 5 MB). Review and edit extracted skills and projects anytime.</p>
        </div>
      </div>

      {user && !user.emailVerified ? (
        <div className="banner banner-warning">
          <span>Please verify your email address (using the link sent to your inbox) to unlock resume uploads.</span>
        </div>
      ) : (
        <div
          className={`dropzone ${dragOver ? 'dragover' : ''}`}
          onDragOver={(e) => { e.preventDefault(); setDragOver(true); }}
          onDragLeave={() => setDragOver(false)}
          onDrop={(e) => {
            e.preventDefault();
            setDragOver(false);
            handleFile(e.dataTransfer.files?.[0]);
          }}
        >
          <p style={{ margin: '0 0 10px', fontWeight: 600 }}>Drag &amp; drop your PDF or DOCX resume here</p>
          <p className="field-hint" style={{ marginBottom: 14 }}>
            Validated by content signature, macro-blocked, and parsed asynchronously.
          </p>
          <label className="btn btn-primary" style={{ cursor: 'pointer' }}>
            {uploadMutation.isPending ? 'Uploading…' : 'Choose PDF / DOCX'}
            <input
              type="file"
              accept=".pdf,.docx"
              style={{ display: 'none' }}
              disabled={uploadMutation.isPending}
              onChange={(e) => handleFile(e.target.files?.[0])}
            />
          </label>
        </div>
      )}

      {listQuery.isLoading ? (
        <SkeletonCard lines={4} />
      ) : listQuery.isError ? (
        <ErrorState message="Could not load resumes." onRetry={() => listQuery.refetch()} />
      ) : listQuery.data!.length === 0 ? (
        <EmptyState
          title="No resumes uploaded yet"
          description="Upload a text-based PDF or DOCX resume so interviews can ask tailored questions about your skills and projects."
        />
      ) : (
        <div className="grid-2" style={{ alignItems: 'start' }}>
          <div className="stack">
            <div className="card stack">
              <h2 style={{ margin: 0 }}>Uploaded Resumes</h2>
              {listQuery.data!.map((r) => (
                <div
                  key={r.id}
                  className="row-between"
                  style={{
                    padding: 12,
                    borderRadius: 8,
                    border: `1px solid ${r.id === activeId ? 'var(--primary)' : 'var(--border)'}`,
                    background: r.id === activeId ? 'var(--primary-soft)' : 'var(--surface)',
                  }}
                >
                  <div>
                    <button
                      type="button"
                      style={{ background: 'none', border: 'none', padding: 0, fontWeight: 600, cursor: 'pointer', color: 'var(--text)' }}
                      onClick={() => setSelectedId(r.id)}
                    >
                      {r.originalFilename}
                    </button>
                    <div className="row" style={{ marginTop: 4 }}>
                      <span className={`badge ${r.parseStatus === 'COMPLETED' ? 'badge-success' : r.parseStatus === 'FAILED' ? 'badge-danger' : 'badge-primary'}`}>
                        {r.parseStatus}
                      </span>
                      {r.active && <span className="badge badge-primary">Active</span>}
                      <span className="field-hint">{Math.round(r.sizeBytes / 1024)} KB</span>
                    </div>
                  </div>
                  <div className="row">
                    {!r.active && (
                      <button
                        type="button"
                        className="btn btn-secondary btn-sm"
                        onClick={() => api.resumes.activate(r.id).then(() => queryClient.invalidateQueries({ queryKey: ['resumes'] }))}
                      >
                        Set active
                      </button>
                    )}
                    <button type="button" className="btn btn-ghost btn-sm" onClick={() => deleteResumeMutation.mutate(r.id)}>
                      Delete
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </div>

          <div className="stack">
            {detailQuery.isLoading || !detail ? (
              <SkeletonCard lines={5} />
            ) : (
              <>
                {(detail.parseStatus === 'PENDING' || detail.parseStatus === 'PROCESSING') && (
                  <div className="banner banner-info" role="status" aria-live="polite">
                    <span>Parsing your resume in the background queue… This updates automatically.</span>
                  </div>
                )}
                {detail.parseStatus === 'FAILED' && (
                  <ErrorState message={detail.parseError ?? 'Resume parsing failed. You can still add skills and projects manually.'} />
                )}

                <div className="card stack">
                  <h2 style={{ margin: 0 }}>Profile Summary</h2>
                  <div className="field">
                    <label htmlFor="res-summary">Summary</label>
                    <textarea
                      id="res-summary"
                      value={summaryDraft ?? detail.summary ?? ''}
                      onChange={(e) => setSummaryDraft(e.target.value)}
                      placeholder="Brief overview of your experience…"
                    />
                  </div>
                  <div className="row-between">
                    <div className="field" style={{ maxWidth: 160 }}>
                      <label htmlFor="res-years">Years experience</label>
                      <input
                        id="res-years"
                        type="number"
                        step="0.5"
                        min="0"
                        max="60"
                        value={yearsDraft ?? (detail.experienceYears?.toString() ?? '')}
                        onChange={(e) => setYearsDraft(e.target.value)}
                      />
                    </div>
                    <button
                      type="button"
                      className="btn btn-primary btn-sm"
                      disabled={saveProfileMutation.isPending}
                      onClick={() =>
                        saveProfileMutation.mutate({
                          id: detail.id,
                          summary: summaryDraft ?? detail.summary ?? '',
                          experienceYears: (yearsDraft ?? detail.experienceYears) !== '' && (yearsDraft ?? detail.experienceYears) != null
                            ? Number(yearsDraft ?? detail.experienceYears)
                            : undefined,
                        })
                      }
                    >
                      Save summary
                    </button>
                  </div>
                </div>

                <div className="card stack">
                  <h2 style={{ margin: 0 }}>Skills ({detail.skills.length})</h2>
                  <div className="chips">
                    {detail.skills.map((s) => (
                      <span key={s.id} className="skill-tag">
                        {s.name}
                        <span className="field-hint">({s.source === 'USER_ADDED' ? 'edited' : 'parsed'})</span>
                        <button
                          type="button"
                          aria-label={`Remove skill ${s.name}`}
                          onClick={() => deleteSkillMutation.mutate({ id: detail.id, skillId: s.id })}
                        >
                          ×
                        </button>
                      </span>
                    ))}
                  </div>
                  <form className="row" onSubmit={onAddSkill}>
                    <input
                      aria-label="New skill name"
                      placeholder="Add skill (e.g. Kubernetes)"
                      value={skillName}
                      onChange={(e) => setSkillName(e.target.value)}
                      style={{ flex: 1, minWidth: 160, padding: '8px 10px', borderRadius: 8, border: '1px solid var(--border-strong)' }}
                    />
                    <select
                      aria-label="Skill category"
                      value={skillCategory}
                      onChange={(e) => setSkillCategory(e.target.value as SkillCategory)}
                      style={{ padding: '8px 10px', borderRadius: 8, border: '1px solid var(--border-strong)' }}
                    >
                      <option value="LANGUAGE">Language</option>
                      <option value="FRAMEWORK">Framework</option>
                      <option value="CLOUD">Cloud</option>
                      <option value="DATA">Data</option>
                      <option value="TOOL">Tool</option>
                      <option value="SOFT_SKILL">Soft skill</option>
                      <option value="OTHER">Other</option>
                    </select>
                    <button type="submit" className="btn btn-secondary btn-sm" disabled={addSkillMutation.isPending}>
                      Add
                    </button>
                  </form>
                </div>

                <div className="card stack">
                  <h2 style={{ margin: 0 }}>Projects ({detail.projects.length})</h2>
                  {detail.projects.map((p) => (
                    <div key={p.id} style={{ padding: 12, borderRadius: 8, border: '1px solid var(--border)' }}>
                      <div className="row-between">
                        <strong>{p.title}</strong>
                        <button
                          type="button"
                          className="btn btn-ghost btn-sm"
                          onClick={() => deleteProjectMutation.mutate({ id: detail.id, projectId: p.id })}
                        >
                          Remove
                        </button>
                      </div>
                      <p style={{ margin: '6px 0', fontSize: 13.5, color: 'var(--text-muted)' }}>{p.description}</p>
                      {p.technologies.length > 0 && (
                        <div className="chips">
                          {p.technologies.map((t) => <span key={t} className="badge badge-neutral">{t}</span>)}
                        </div>
                      )}
                    </div>
                  ))}
                  <form className="stack" onSubmit={onAddProject} style={{ borderTop: '1px solid var(--border)', paddingTop: 14 }}>
                    <strong style={{ fontSize: 14 }}>Add project</strong>
                    <div className="field">
                      <label htmlFor="proj-title">Title</label>
                      <input id="proj-title" required value={projTitle} onChange={(e) => setProjTitle(e.target.value)} />
                    </div>
                    <div className="field">
                      <label htmlFor="proj-desc">Description</label>
                      <textarea id="proj-desc" required style={{ minHeight: 72 }} value={projDesc} onChange={(e) => setProjDesc(e.target.value)} />
                    </div>
                    <div className="field">
                      <label htmlFor="proj-tech">Technologies (comma-separated)</label>
                      <input id="proj-tech" placeholder="Java, Spring Boot, PostgreSQL" value={projTech} onChange={(e) => setProjTech(e.target.value)} />
                    </div>
                    <div>
                      <button type="submit" className="btn btn-secondary btn-sm" disabled={addProjectMutation.isPending}>
                        Add project
                      </button>
                    </div>
                  </form>
                </div>
              </>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
