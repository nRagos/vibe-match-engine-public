export default function PillButton({children, active, onClick}) {

    return (
    <button
        className={active ? "pill-active" : "pill"}
        onClick={onClick}
    >
        {children}
    </button>
);


}
