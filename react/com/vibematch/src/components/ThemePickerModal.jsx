import Modal from "./screen elements/Modal";
import ThemeOptions from "./ThemeOptions";

// benched - themes moved into the settings drawer itself (UI review). kept around
// as a thin wrapper in case we ever want the popup version back
export default function ThemePickerModal({ open, onClose }) {
    return (
        <Modal
            open={open}
            onClose={onClose}
            title="Pick a look"
            subtitle="Changes the whole app, right away"
            maxWidth="560px"
        >
            <ThemeOptions />
        </Modal>
    );
}
