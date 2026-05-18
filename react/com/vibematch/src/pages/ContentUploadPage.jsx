import { FileUpload } from "../components/screen elements/FileUpload";
import { ExitButton } from "../components/screen elements/Exit";
import Container from "../components/screen elements/Container";
import { useState } from "react";

export default function ContentUploadPage() {
    const [creatorId, setCreatorId] = useState("");

    return (
        <div style={{ position: "relative", padding: "2rem" }}>
            <ExitButton />
            <h1>Upload Creator Content</h1>
            <Container>
                <p className="form-label">SELECT CREATOR CSV AND CONTENT FILES TO UPLOAD</p>
                <input
                    className="textbox"
                    value={creatorId}
                    onChange={(event) => setCreatorId(event.target.value)}
                    placeholder="Creator ID fallback if no CSV is attached"
                    style={{ marginBottom: "1rem" }}
                />
                <FileUpload creatorId={creatorId.trim()} />
            </Container>
        </div>
    );
}
