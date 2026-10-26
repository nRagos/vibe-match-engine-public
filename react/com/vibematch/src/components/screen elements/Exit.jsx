import { useNavigate } from 'react-router-dom';
import { X } from 'lucide-react';

// back to wherever they came from. style prop nudges it when top-right crowds something
export function ExitButton({ style }) {
    const navigate = useNavigate();

    const handleExit = () => {
        if (window.history.state?.idx > 0) navigate(-1);
        else navigate("/");
    };

    return (
        <button
            className= "exit-button"
            type="button"
            aria-label="Go back"
            style={style}
            onClick={handleExit}
        >
           {/* swapped the keyboard × for a proper icon, crispier at every size */}
           <X size={18} />
        </button>
    );
}
