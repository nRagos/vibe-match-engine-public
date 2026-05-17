export default function TextBox({label, name, value, onChange, placeholder, multiline, type}) {

    return (
        <div>
            <label className= "form-label">{label}</label>
            {multiline
    ? <textarea name={name} value={value} onChange={onChange} placeholder={placeholder} className= "form-input"/>
    : <input type={type || "text"} name={name} value={value} onChange={onChange} placeholder={placeholder} className= "form-input"/>
}
        
        </div>

    );
}
