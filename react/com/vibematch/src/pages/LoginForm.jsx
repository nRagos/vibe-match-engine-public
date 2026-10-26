import { useForm } from 'react-hook-form';
import Container from '../components/screen elements/Container';
import { useState } from 'react';

export default function Login() {
  const [validated, setValidated] = useState(false);
  // onChange mode = it complains as you type, not after you've given up
  const { register, handleSubmit, formState: { errors } } = useForm({
    mode: 'onChange'
  });

  // no auth behind this yet - just proves the form validates
  function onSubmit() {
    setValidated(true);
  }

  return (
    <div className="page-narrow">
      <h1>Login preview</h1>
      <p>Account sign-in is not connected in this build. This form only validates your inputs.</p>
      {/* this page was rocking bare unstyled inputs for ages, finally dressed it up */}
      <Container>
        {/* Form uses handleSubmit from react-hook-form to validate before calling onSubmit */}
        <form onSubmit={handleSubmit(onSubmit)} onChange={() => setValidated(false)}>
          <div style={{ marginBottom: '1rem' }}>
            <label className="form-label" htmlFor="login-name">Name</label>
            {/* register('name') connects this input to react-hook-form state */}
            {/* required validation ensures field isn't empty */}
            <input
              id="login-name"
              className="form-input"
              type="text"
              placeholder="John Smith"
              {...register('name', { required: "Name is required" })}
            />
            {/* Display validation error if name field has errors */}
            {errors.name && (
              <p className="error-text">{errors.name.message}</p>
            )}
          </div>

          <div style={{ marginBottom: '1rem' }}>
            <label className="form-label" htmlFor="login-password">Password</label>
            {/* register('password') with multiple validations */}
            <input
              id="login-password"
              className="form-input"
              type="password"
              placeholder="********"
              {...register('password', {
                required: "Password is required", // Must not be empty
                minLength: { value: 4, message: "Password must be at least 4 characters" }, // This is bare minimum validation, read react hook documentation for more options
                maxLength: { value: 20, message: "Password must be 20 characters or fewer" } // Maximum length
              })}
            />
            {/* Display validation error if password field has errors */}
            {errors.password && (
              <p className="error-text">{errors.password.message}</p>
            )}
          </div>

          {/* Submit button triggers form validation and onSubmit if valid */}
          <button type="submit" className="btn-primary">Validate form</button>
          {validated && <p role="status">The form is valid. Sign-in is not connected.</p>}
        </form>
      </Container>
    </div>
  );
}
