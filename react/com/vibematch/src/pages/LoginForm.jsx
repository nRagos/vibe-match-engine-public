import { useForm } from 'react-hook-form';

// LoginForm component handles user authentication with form validation
export default function Login() {
  // useForm hook from react-hook-form manages form state, validation, and submission
  // mode: 'onChange' enables real-time validation as user types
  const { register, handleSubmit, formState: { errors } } = useForm({
    mode: 'onChange'
  });

  // onSubmit is called when form is submitted successfully (all validations pass)
  // 'data' contains the form values: { name: string, password: string }
  function onSubmit(data) {
    alert(`Username: ${data.name}, Password: ${data.password}`);
    // In a real app, this would send data to a backend API for authentication
  }

  return (
    <div>
      <h1>Login</h1>
      {/* Form uses handleSubmit from react-hook-form to validate before calling onSubmit */}
      <form onSubmit={handleSubmit(onSubmit)}>
        <div style={{ marginBottom: '10px' }}>
          <label>
            {/* register('name') connects this input to react-hook-form state */}
            {/* required validation ensures field isn't empty */}
            <input
              type="name"
              placeholder="John Smith"
              {...register('name', { required: "Name is required" })}
            />
          </label>
          {/* Display validation error if name field has errors */}
          {errors.name && (
            <p style={{ color: 'crimson' }}>{errors.name.message}</p>
          )}
        </div>

        <div style={{ marginBottom: '10px' }}>
          <label>
            Password
            {/* register('password') with multiple validations */}
            <input
              type="password"
              placeholder="********"
              {...register('password', {
                required: "Password is required", // Must not be empty
                minLength: { value: 4, message: "Password must be at least 4 characters" }, // This is bare minimum validation, read react hook documentation for more options
                maxLength: { value: 20, message: "Password must be less than 20 characters" } // Maximum length
              })}
            />
          </label>
          {/* Display validation error if password field has errors */}
          {errors.password && (
            <p style={{ color: 'crimson' }}>{errors.password.message}</p>
          )}
        </div>

        {/* Submit button triggers form validation and onSubmit if valid */}
        <button type="submit">Login</button>
      </form>
    </div>
  );
}

