import { useId } from "react";

// A label and its validation message stay associated with the input.
export default function TextBox({label, name, value, onChange, onBlur, error, placeholder, multiline, type, min}) {

    const inputClass = error ? "form-input form-input--invalid" : "form-input";
    const inputId = useId();
    // screen readers need to be told which message belongs to which box
    const errorId = `${inputId}-error`;
    const errorProps = error ? { "aria-invalid": "true", "aria-describedby": errorId } : {};

    return (
        <div>
            <label className="form-label" htmlFor={inputId}>{label}</label>
            {multiline
    ? <textarea id={inputId} name={name} value={value} onChange={onChange} onBlur={onBlur} placeholder={placeholder} className={inputClass} {...errorProps}/>
    : <input id={inputId} type={type || "text"} name={name} value={value} onChange={onChange} onBlur={onBlur} placeholder={placeholder} min={min} className={inputClass} {...errorProps}/>
}
            {error && <p className="field-error" id={errorId}>{error}</p>}

        </div>

    );
}
