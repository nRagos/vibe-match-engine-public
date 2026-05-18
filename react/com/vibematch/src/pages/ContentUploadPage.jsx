import { FileUpload } from "../components/screen elements/FileUpload";
import { ExitButton } from "../components/screen elements/Exit";
import Container from "../components/screen elements/Container";

export default function ContentUploadPage() {
    return (
        <div style={{ position: "relative", padding: "2rem" }}>
            <ExitButton />
            <h1>Upload Creator Content</h1>
            <Container>
                <p className="form-label">SELECT FILES OR FOLDERS TO UPLOAD — VIDEO, AUDIO, OR IMAGE</p>
                <FileUpload />
            </Container>
        </div>
    );
}
