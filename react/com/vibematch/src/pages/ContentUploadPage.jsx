import { FileUpload } from "../components/screen elements/FileUpload";
import { ExitButton } from "../components/screen elements/Exit";
import Container from "../components/screen elements/Container";
import { useState } from "react";

export default function ContentUploadPage() {
    const [creatorId, setCreatorId] = useState("");

    return (
        // page-narrow keeps the form from stretching across the whole screen
        <div className="page-narrow" style={{ position: "relative" }}>
            <ExitButton />
            <h1>Upload Creator Content</h1>
            <Container>
                <p className="form-label">SELECT CREATOR CSV AND CONTENT FILES TO UPLOAD</p>
                {/* this used to be className="textbox" which... didn't exist anywhere lol */}
                <input
                    className="form-input"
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
