export default function PillButton({children, active, onClick, style, disabled = false}) {

    return (
    <button
        className={active ? "pill-active" : "pill"}
        style={style}
        onClick={onClick}
        disabled={disabled}
    >
        {children}
    </button>
);


}
