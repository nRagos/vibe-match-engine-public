import { useForm } from 'react-hook-form';
import Container from '../components/screen elements/Container';

export default function Login() {
  // onChange mode = it complains as you type, not after you've given up
  const { register, handleSubmit, formState: { errors } } = useForm({
    mode: 'onChange'
  });

  // no auth behind this yet - just proves the form validates
  function onSubmit(data) {
    // never echo a typed password back onto the screen, even in a demo
    alert(`Username: ${data.name}`);
  }

  return (
    <div className="page-narrow">
      <h1>Login</h1>
      {/* this page was rocking bare unstyled inputs for ages, finally dressed it up */}
      <Container>
        {/* Form uses handleSubmit from react-hook-form to validate before calling onSubmit */}
        <form onSubmit={handleSubmit(onSubmit)}>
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
                maxLength: { value: 20, message: "Password must be less than 20 characters" } // Maximum length
              })}
            />
            {/* Display validation error if password field has errors */}
            {errors.password && (
              <p className="error-text">{errors.password.message}</p>
            )}
          </div>

          {/* Submit button triggers form validation and onSubmit if valid */}
          <button type="submit" className="btn-primary">Login</button>
        </form>
      </Container>
    </div>
  );
}
