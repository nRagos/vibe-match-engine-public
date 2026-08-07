import { useNavigate } from 'react-router-dom';
import { X } from 'lucide-react';

// back to wherever they came from. style prop nudges it when top-right crowds something
export function ExitButton({ style }) {
    const navigate = useNavigate();

    const handleExit = () => {
        navigate(-1);
    };

    return (
        <button
            className= "exit-button"
            style={style}
            onClick={handleExit}
        >
           {/* swapped the keyboard × for a proper icon, crispier at every size */}
           <X size={18} />
        </button>
    );
}
