


export default function LoadingPage() {

    return (
        <div style={{
            width: "48px",
            height: "48px",
            border: "5px solid #e0e0e0",
            borderTop: "5px solid #1F2330", // this is the spinny part i think
            borderRadius: "50%",
            animation: "spin 1s linear infinite",
        }}>   
            <p>
                loading...
            </p>

            <style>{`
    @keyframes spin {to { transform: rotate(360deg); }}
                  `}</style>
        </div>
    );
}