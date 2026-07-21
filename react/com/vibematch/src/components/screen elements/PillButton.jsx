export default function PillButton({children, active, onClick, style}) {

    return (
    <button
        className={active ? "pill-active" : "pill"}
        style={style}
        onClick={onClick}
    >
        {children}
    </button>
);


}
