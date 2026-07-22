

// shows a spinner while we wait for the backend to do its thing.
// the actual spinning lives in the .spinner class in index.css now
export default function LoadingPage() {

    return (
        <div style={{
            display: "flex",
            flexDirection: "column",
            alignItems: "center",
            gap: "1rem",
            margin: "4rem auto",
        }}>
            <div className="spinner" />
            {/* fun fact: this text used to render INSIDE the circle. we don't talk about it */}
            <p className="form-label">loading...</p>
        </div>
    );
}
