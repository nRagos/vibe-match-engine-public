// a labelled input. now with an optional error message that turns the border red and
// prints the complaint underneath - pass no error and it looks exactly like it always did
export default function TextBox({label, name, value, onChange, onBlur, error, placeholder, multiline, type}) {

    const inputClass = error ? "form-input form-input--invalid" : "form-input";
    // screen readers need to be told which message belongs to which box
    const errorId = `${name}-error`;
    const errorProps = error ? { "aria-invalid": "true", "aria-describedby": errorId } : {};

    return (
        <div>
            <label className= "form-label">{label}</label>
            {multiline
    ? <textarea name={name} value={value} onChange={onChange} onBlur={onBlur} placeholder={placeholder} className={inputClass} {...errorProps}/>
    : <input type={type || "text"} name={name} value={value} onChange={onChange} onBlur={onBlur} placeholder={placeholder} className={inputClass} {...errorProps}/>
}
            {error && <p className="field-error" id={errorId}>{error}</p>}

        </div>

    );
}
