// I will create an exit button that will take the user back to the previos page they were on. I will use the useHistory hook from react-router-dom to achieve this.

import { useNavigate } from 'react-router-dom';
import { X } from 'lucide-react';

// optional style prop lets a page nudge the button around when the default
// top-right spot crowds something (looking at you, giant match score)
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
