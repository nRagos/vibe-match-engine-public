import axios from 'axios';
import { FileAudio, FileIcon, FileImage, FileText, FileVideo, FolderPlus, Plus, Trash2, Upload, X } from 'lucide-react';
import { useState } from 'react';

// TODO: update this to the Spring Boot endpoint when the content upload controller is built
// iteration 1: points to the local Express upload server, not Spring Boot
const UPLOAD_URL = "http://localhost:8080/api/v1/content/upload";

const MAX_FILE_SIZE = 100 * 1024 * 1024; // 100 MB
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

    // Shared handler for both the file picker and the folder picker.
    // Folder picks arrive as a flat file list where each file carries a
    // webkitRelativePath like "MyFolder/sub/clip.mp4".
    function handleFileSelect(e) {
        const picked = e.target.files;
        if (!picked?.length) return;

        const rejected = [];
        const candidates = [];

        Array.from(picked).forEach((file) => {
            // webkitRelativePath is set for folder picks, empty for plain file picks
            const path = file.webkitRelativePath || file.name;
            const folder = file.webkitRelativePath ? file.webkitRelativePath.split('/')[0] : null;

        Array.from(e.target.files).forEach((file) => {
            if (isCsvFile(file)) {
                if (creatorCsv || accepted.some((item) => item.kind === 'creatorCsv')) {
                    rejected.push(`${file.name} — only one creator CSV can be attached per upload batch`);
                } else {
                    accepted.push({ kind: 'creatorCsv', file });
                }
            } else if (!isAllowedContentType(file)) {
                rejected.push(`${file.name} — unsupported file type (${file.type || 'unknown'})`);
            } else if (file.size > MAX_FILE_SIZE) {
                rejected.push(`${path} — exceeds 100 MB limit (${formatFileSize(file.size)})`);
            } else {
                accepted.push({
                    kind: 'content',
                    file,
                    progress: 0,
                    uploaded: false,
                    status: 'Ready',
                    id: `${file.name}-${file.lastModified}`
                });
            }
        });

        setErrors(rejected);
        const selectedCsv = accepted.find((item) => item.kind === 'creatorCsv');
        if (selectedCsv) setCreatorCsv(selectedCsv.file);

        const acceptedContent = accepted.filter((item) => item.kind === 'content');
        if (acceptedContent.length) setFiles((prev) => [...prev, ...acceptedContent]);

        // reset so picking the same file/folder again still fires onChange
        e.target.value = '';
    }

    async function handleUpload() {
        if (files.length === 0 || uploading) return;
        if (!creatorCsv && !creatorId) {
            setErrors(["Attach a creator CSV or enter a creator ID before uploading content."]);
            return;
        }

        setUploading(true);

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
                                status: progress >= 100 ? 'Analysing content' : 'Uploading'
                            } : f)
                        );
                    },
                });

                setFiles((prev) =>
                    prev.map((f) => f.id === fileWithProgress.id ? {
                        ...f,
                        uploaded: true,
                        progress: 100,
                        status: 'Uploaded and analysed'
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

    // distinct top-level folders currently staged
    const folderCount = new Set(files.map((f) => f.folder).filter(Boolean)).size;

    return (
        <div style={{ display: "flex", flexDirection: "column", gap: "1rem" }}>

            {/* file picker + folder picker + action buttons */}
            <div style={{ display: "flex", gap: "0.5rem", flexWrap: "wrap" }}>
                <>
                    <input
                        type="file"
                        ref={inputRef}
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
                </>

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
                    disabled={files.length === 0 || uploading}
                    className="btn-secondary"
                    style={{ display: "flex", alignItems: "center", gap: "0.4rem", opacity: files.length === 0 || uploading ? 0.5 : 1 }}
                >
                    <Trash2 size={16} /> Clear All
                </button>
            </div>

            {creatorCsv && (
                <div className="file-item">
                    <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: "0.75rem" }}>
                        <div style={{ display: "flex", alignItems: "center", gap: "0.75rem" }}>
                            <FileText size={32} color="#1F2330" />
                            <div style={{ textAlign: "left" }}>
                                <p style={{ fontFamily: "var(--custom-body)", fontWeight: "600", color: "#1F2330", margin: 0 }}>
                                    Creator CSV: {creatorCsv.name}
                                </p>
                                <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "#888", margin: 0 }}>
                                    Used to create or update the creator for every content file in this batch
                                </p>
                            </div>
                        </div>
                        {!uploading && (
                            <button onClick={() => setCreatorCsv(null)} style={{ background: "none", border: "none", cursor: "pointer", padding: 0 }}>
                                <X size={16} color="#1F2330" />
                            </button>
                        )}
                    </div>
                </div>
            )}

            {/* rejected file errors */}
            {errors.length > 0 && (
                <div style={{ display: "flex", flexDirection: "column", gap: "0.4rem" }}>
                    {errors.map((msg, i) => (
                        <p key={i} style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "#c0392b", margin: 0 }}>
                            ✕ {msg}
                        </p>
                    ))}
                </div>
            )}

            {/* file list */}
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
                    <Icon size={32} color="#1F2330" />
                    <div style={{ textAlign: "left" }}>
                        <p style={{ fontFamily: "var(--custom-body)", fontWeight: "600", color: "#1F2330", margin: 0 }}>{file.file.name}</p>
                        <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "#888", margin: 0 }}>
                            {file.folder && `${file.folder} • `}
                            {formatFileSize(file.file.size)} • {file.file.type || 'Unknown type'}
                        </p>
                    </div>
                </div>
                {!uploading && (
                    <button onClick={() => onRemove(file.id)} style={{ background: "none", border: "none", cursor: "pointer", padding: 0 }}>
                        <X size={16} color="#1F2330" />
                    </button>
                )}
            </div>

            {/* progress bar */}
            <div className="progress-track">
                <div className="progress-fill" style={{ width: `${file.progress}%` }} />
            </div>
            <p style={{ fontFamily: "var(--custom-badge)", fontSize: "11px", color: "#1F2330", textAlign: "right", margin: 0 }}>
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
