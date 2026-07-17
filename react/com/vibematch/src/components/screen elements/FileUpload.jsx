import axios from 'axios';
import { FileAudio, FileIcon, FileImage, FileText, FileVideo, FolderPlus, Plus, Trash2, Upload, X } from 'lucide-react';
import { useRef, useState } from 'react';

const UPLOAD_URL = "http://localhost:8080/api/v1/content/upload";

const MAX_FILE_SIZE = 100 * 1024 * 1024;
// what a creator id fallback needs to look like before we bother sending it to the backend
const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const isCsvFile = (file) => file.type === 'text/csv' || file.name.toLowerCase().endsWith('.csv');
const isAllowedContentType = (file) => {
    const type = file.type || '';
    return type.startsWith('video/') || type.startsWith('image/') || type.startsWith('audio/');
};

export function FileUpload({ creatorId = "" }) {
    const [files, setFiles] = useState([]);
    const [creatorCsv, setCreatorCsv] = useState(null);
    const [uploading, setUploading] = useState(false);
    const [errors, setErrors] = useState([]);
    const fileInputRef = useRef(null);
    const folderInputRef = useRef(null);

    function handleFileSelect(e) {
        const picked = e.target.files;
        if (!picked?.length) return;

        const rejected = [];
        const accepted = [];

        Array.from(picked).forEach((file) => {
            const path = file.webkitRelativePath || file.name;
            const folder = file.webkitRelativePath ? file.webkitRelativePath.split('/')[0] : null;

            if (isCsvFile(file)) {
                if (creatorCsv || accepted.some((item) => item.kind === 'creatorCsv')) {
                    rejected.push(`${path} — only one creator CSV can be attached per upload batch`);
                } else {
                    accepted.push({ kind: 'creatorCsv', file });
                }
            } else if (!isAllowedContentType(file)) {
                rejected.push(`${path} — unsupported file type (${file.type || 'unknown'})`);
            } else if (file.size > MAX_FILE_SIZE) {
                rejected.push(`${path} — exceeds 100 MB limit (${formatFileSize(file.size)})`);
            } else {
                accepted.push({
                    kind: 'content',
                    file,
                    folder,
                    progress: 0,
                    uploaded: false,
                    status: 'Ready',
                    id: `${path}-${file.lastModified}`,
                });
            }
        });

        // pile new rejections onto whatever's already there instead of wiping the
        // first batch's warnings out - those files are still sitting there staged
        setErrors((prev) => [...prev, ...rejected]);

        const selectedCsv = accepted.find((item) => item.kind === 'creatorCsv');
        if (selectedCsv) setCreatorCsv(selectedCsv.file);

        const acceptedContent = accepted.filter((item) => item.kind === 'content');
        if (acceptedContent.length) setFiles((prev) => [...prev, ...acceptedContent]);

        e.target.value = '';
    }

    async function handleUpload() {
        if (files.length === 0 || uploading) return;
        if (!creatorCsv && !creatorId) {
            setErrors(["Attach a creator CSV or enter a creator ID before uploading content."]);
            return;
        }
        // no csv means the backend is trusting whatever's typed in the id field -
        // catch a garbage id here instead of letting it fail mysteriously per-file later
        if (!creatorCsv && creatorId && !UUID_PATTERN.test(creatorId)) {
            setErrors([`"${creatorId}" doesn't look like a valid creator ID (expected a UUID).`]);
            return;
        }

        setUploading(true);
        setErrors([]);

        const uploadPromises = files.map(async (fileWithProgress) => {
            const formData = new FormData();
            formData.append('file', fileWithProgress.file);
            if (creatorId) formData.append('creatorId', creatorId);
            if (creatorCsv) formData.append('creatorCsv', creatorCsv);

            try {
                setFiles((prev) =>
                    prev.map((f) => f.id === fileWithProgress.id ? { ...f, status: 'Uploading' } : f)
                );

                await axios.post(UPLOAD_URL, formData, {
                    onUploadProgress: (progressEvent) => {
                        const progress = Math.round((progressEvent.loaded * 100) / (progressEvent.total || 1));
                        setFiles((prev) =>
                            prev.map((f) => f.id === fileWithProgress.id ? {
                                ...f,
                                progress,
                                status: progress >= 100 ? 'Analysing content' : 'Uploading',
                            } : f)
                        );
                    },
                });

                setFiles((prev) =>
                    prev.map((f) => f.id === fileWithProgress.id ? {
                        ...f,
                        uploaded: true,
                        progress: 100,
                        status: 'Uploaded and analysed',
                    } : f)
                );
            } catch (error) {
                console.error("Upload failed for:", fileWithProgress.file.name, error);
                const message = error.response?.data?.message || error.message || 'Upload failed';
                setErrors((prev) => [...prev, `${fileWithProgress.file.name} — ${message}`]);
                setFiles((prev) =>
                    prev.map((f) => f.id === fileWithProgress.id ? { ...f, status: 'Failed' } : f)
                );
            }
        });

        await Promise.all(uploadPromises);
        setUploading(false);
    }

    function removeFile(id) {
        setFiles((prev) => prev.filter((f) => f.id !== id));
    }

    function handleClear() {
        setFiles([]);
        setCreatorCsv(null);
        setErrors([]);
    }

    const folderCount = new Set(files.map((f) => f.folder).filter(Boolean)).size;

    return (
        <div style={{ display: "flex", flexDirection: "column", gap: "1rem" }}>
            <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap" }}>
                <input
                    type="file"
                    ref={fileInputRef}
                    onChange={handleFileSelect}
                    multiple
                    accept=".csv,text/csv,video/*,image/*,audio/*"
                    style={{ display: "none" }}
                    id="file-upload"
                    disabled={uploading}
                />
                <label htmlFor="file-upload" className="btn-secondary" style={{ cursor: "pointer", display: "flex", alignItems: "center", gap: "0.4rem" }}>
                    <Plus size={16} /> Select Files
                </label>

                <input
                    type="file"
                    ref={folderInputRef}
                    onChange={handleFileSelect}
                    multiple
                    webkitdirectory=""
                    style={{ display: "none" }}
                    id="folder-upload"
                    disabled={uploading}
                />
                <label htmlFor="folder-upload" className="btn-secondary" style={{ cursor: "pointer", display: "flex", alignItems: "center", gap: "0.4rem" }}>
                    <FolderPlus size={16} /> Select Folder
                </label>

                <button
                    onClick={handleUpload}
                    disabled={files.length === 0 || uploading}
                    className="btn-primary"
                    style={{ display: "flex", alignItems: "center", gap: "0.4rem", opacity: files.length === 0 || uploading ? 0.5 : 1 }}
                >
                    <Upload size={16} /> Upload
                </button>

                <button
                    onClick={handleClear}
                    disabled={(files.length === 0 && !creatorCsv) || uploading}
                    className="btn-secondary"
                    style={{ display: "flex", alignItems: "center", gap: "0.4rem", opacity: (files.length === 0 && !creatorCsv) || uploading ? 0.5 : 1 }}
                >
                    <Trash2 size={16} /> Clear All
                </button>
            </div>

            {folderCount > 0 && (
                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text-h)", margin: 0 }}>
                    {folderCount} folder{folderCount === 1 ? '' : 's'} staged
                </p>
            )}

            {creatorCsv && (
                <div className="file-item">
                    <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "0.75rem" }}>
                        <div style={{ display: "flex", alignItems: "center", gap: "0.75rem" }}>
                            <FileText size={32} color="var(--text-h)" />
                            <div style={{ textAlign: "left" }}>
                                <p style={{ fontFamily: "var(--custom-body)", fontWeight: "600", color: "var(--text-h)", margin: 0 }}>
                                    Creator CSV: {creatorCsv.name}
                                </p>
                                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", margin: 0 }}>
                                    Used to create or update the creator for every content file in this batch
                                </p>
                            </div>
                        </div>
                        {!uploading && (
                            <button onClick={() => setCreatorCsv(null)} style={{ background: "none", border: "none", cursor: "pointer", padding: 0 }}>
                                <X size={16} color="var(--text-h)" />
                            </button>
                        )}
                    </div>
                </div>
            )}

            {errors.length > 0 && (
                <div style={{ display: "flex", flexDirection: "column", gap: "0.4rem" }}>
                    {errors.map((msg, i) => (
                        <p key={i} style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--error)", margin: 0 }}>
                            x {msg}
                        </p>
                    ))}
                </div>
            )}

            {files.length > 0 && (
                <div style={{ display: "flex", flexDirection: "column", gap: "0.5rem" }}>
                    {files.map((file) => (
                        <FileItem key={file.id} file={file} onRemove={removeFile} uploading={uploading} />
                    ))}
                </div>
            )}
        </div>
    );
}

function FileItem({ file, onRemove, uploading }) {
    const Icon = getFileIcon(file.file.type);

    return (
        <div className="file-item">
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start" }}>
                <div style={{ display: "flex", alignItems: "center", gap: "0.75rem" }}>
                    <Icon size={32} color="var(--text-h)" />
                    <div style={{ textAlign: "left" }}>
                        <p style={{ fontFamily: "var(--custom-body)", fontWeight: "600", color: "var(--text-h)", margin: 0 }}>{file.file.name}</p>
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text)", margin: 0 }}>
                            {file.folder && `${file.folder} • `}
                            {formatFileSize(file.file.size)} • {file.file.type || 'Unknown type'}
                        </p>
                    </div>
                </div>
                {!uploading && (
                    <button onClick={() => onRemove(file.id)} style={{ background: "none", border: "none", cursor: "pointer", padding: 0 }}>
                        <X size={16} color="var(--text-h)" />
                    </button>
                )}
            </div>

            <div className="progress-track">
                <div className="progress-fill" style={{ width: `${file.progress}%` }} />
            </div>
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "var(--text-h)", textAlign: "right", margin: 0 }}>
                {file.uploaded ? "Uploaded ✓" : `${file.status} • ${Math.round(file.progress)}%`}
            </p>
        </div>
    );
}

const getFileIcon = (mimeType) => {
    if (!mimeType) return FileIcon;
    if (mimeType.startsWith('image/')) return FileImage;
    if (mimeType.startsWith('video/')) return FileVideo;
    if (mimeType.startsWith('audio/')) return FileAudio;
    if (mimeType === 'application/pdf') return FileText;
    return FileIcon;
};

const formatFileSize = (bytes) => {
    if (bytes === 0) return '0 B';
    const k = 1024;
    const sizes = ['B', 'KB', 'MB', 'GB'];
    const i = Math.floor(Math.log(bytes) / Math.log(k));
    return `${parseFloat((bytes / Math.pow(k, i)).toFixed(1))} ${sizes[i]}`;
};
