// I will create an exit button that will take the user back to the previos page they were on. I will use the useHistory hook from react-router-dom to achieve this.

import { useNavigate } from 'react-router-dom';

export function ExitButton() {
    const navigate = useNavigate();

    const handleExit = () => {
        navigate(-1);
    };

    return (
        <button 
            className= "exit-button"
            onClick={handleExit}
        >
           × 
        </button>
    );
}
